package com.supplytrace.modules.admin.application;

import com.supplytrace.modules.admin.api.DltDtos.*;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.*;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.*;
import org.apache.kafka.common.errors.*;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.*;

@Service
@RequiredArgsConstructor
public class DltManagementService {
  private final ConsumerFactory<Object, Object> consumers;
  private final KafkaTemplate<Object, Object> kafka;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final PlatformTransactionManager transactions;
  private final ObjectMapper json;
  private static final Map<String, String> TOPICS =
      Map.of(
          "domain.events.dlt",
          "domain.events",
          "gps.telemetry.dlt",
          "gps.telemetry",
          "ai.extraction.dlt",
          "ai.extraction");

  private String target(String topic) {
    String target = TOPICS.get(topic);
    if (target == null) throw new BusinessRuleException("Unknown dead-letter topic.");
    return target;
  }

  private KafkaConsumer<String, String> consumer() {
    var config = new HashMap<String, Object>(consumers.getConfigurationProperties());
    config.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
    config.put(ConsumerConfig.GROUP_ID_CONFIG, "admin-dlt-" + UUID.randomUUID());
    config.put(ConsumerConfig.ALLOW_AUTO_CREATE_TOPICS_CONFIG, false);
    config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "none");
    config.put(ConsumerConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, 3000);
    config.put(ConsumerConfig.REQUEST_TIMEOUT_MS_CONFIG, 3000);
    config.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 50);
    config.put(ConsumerConfig.FETCH_MAX_BYTES_CONFIG, 1024 * 1024);
    config.put(ConsumerConfig.MAX_PARTITION_FETCH_BYTES_CONFIG, 1024 * 1024);
    return new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer());
  }

  private List<TopicPartition> partitions(KafkaConsumer<String, String> consumer, String topic) {
    try {
      var parts = consumer.partitionsFor(topic, Duration.ofSeconds(2));
      return parts == null
          ? List.of()
          : parts.stream().map(p -> new TopicPartition(topic, p.partition())).toList();
    } catch (UnknownTopicOrPartitionException
        | org.apache.kafka.common.errors.TimeoutException ex) {
      return List.of();
    }
  }

  public List<RecordView> list(String topic, int requested) {
    target(topic);
    int limit = Math.max(1, Math.min(50, requested));
    try (var consumer = consumer()) {
      var parts = partitions(consumer, topic);
      if (parts.isEmpty()) return List.of();
      consumer.assign(parts);
      var begins = consumer.beginningOffsets(parts, Duration.ofSeconds(2));
      var ends = consumer.endOffsets(parts, Duration.ofSeconds(2));
      for (var part : parts)
        consumer.seek(part, Math.max(begins.get(part), ends.get(part) - limit));
      var rows = new ArrayList<ConsumerRecord<String, String>>();
      long deadline = System.nanoTime() + 3_000_000_000L;
      while (System.nanoTime() < deadline) {
        boolean done = true;
        for (var part : parts)
          if (consumer.position(part, Duration.ofMillis(500)) < ends.get(part)) {
            done = false;
            break;
          }
        if (done) break;
        for (var row : consumer.poll(Duration.ofMillis(150))) {
          var part = new TopicPartition(topic, row.partition());
          if (row.offset() < ends.get(part)) rows.add(row);
        }
      }
      return rows.stream()
          .sorted(
              Comparator.comparingLong((ConsumerRecord<String, String> r) -> r.timestamp())
                  .thenComparingInt(ConsumerRecord::partition)
                  .thenComparingLong(ConsumerRecord::offset)
                  .reversed())
          .limit(limit)
          .map(this::view)
          .toList();
    } catch (KafkaException ex) {
      throw unavailable();
    }
  }

  public ReplayResult replay(String topic, ReplayRequest input) {
    String destination = target(topic);
    int replayed = 0;
    boolean failed = false, interrupted = false;
    var unique = new LinkedHashSet<>(input.records());
    try (var consumer = consumer()) {
      var parts = partitions(consumer, topic);
      if (!parts.isEmpty()) {
        consumer.assign(parts);
        consumer.pause(parts);
        var begins = consumer.beginningOffsets(parts, Duration.ofSeconds(2));
        var ends = consumer.endOffsets(parts, Duration.ofSeconds(2));
        for (var ref : unique) {
          var part = new TopicPartition(topic, ref.partition());
          if (!parts.contains(part)
              || ref.offset() < begins.get(part)
              || ref.offset() >= ends.get(part)) continue;
          consumer.pause(parts);
          consumer.resume(List.of(part));
          consumer.seek(part, ref.offset());
          ConsumerRecord<String, String> found = null;
          long deadline = System.nanoTime() + 2_000_000_000L;
          while (found == null && System.nanoTime() < deadline) {
            boolean passed = false;
            for (var record : consumer.poll(Duration.ofMillis(100))) {
              if (record.partition() != ref.partition()) continue;
              if (record.offset() == ref.offset()) {
                found = record;
                break;
              }
              if (record.offset() > ref.offset()) passed = true;
            }
            if (passed || consumer.position(part, Duration.ofMillis(500)) > ref.offset()) break;
          }
          if (found == null) continue;
          var message =
              new ProducerRecord<Object, Object>(
                  destination, null, null, found.key(), found.value(), found.headers());
          try {
            kafka.send(message).get(5, TimeUnit.SECONDS);
            replayed++;
          } catch (InterruptedException ex) {
            interrupted = true;
            failed = true;
            break;
          } catch (java.util.concurrent.ExecutionException
              | java.util.concurrent.TimeoutException
              | RuntimeException ex) {
            failed = true;
            break;
          }
        }
      }
    } catch (KafkaException ex) {
      failed = true;
    }
    int delivered = replayed, skipped = input.records().size() - replayed;
    boolean uncertain = failed;
    new TransactionTemplate(transactions)
        .executeWithoutResult(
            status ->
                audit.record(
                    actors.current().userId(),
                    null,
                    null,
                    "DLT_REPLAYED",
                    "KAFKA_TOPIC",
                    null,
                    Map.of(
                        "topic",
                        topic,
                        "targetTopic",
                        destination,
                        "replayedCount",
                        delivered,
                        "skippedCount",
                        skipped,
                        "acknowledgementUncertain",
                        uncertain)));
    if (interrupted) Thread.currentThread().interrupt();
    if (failed)
      throw new DomainException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "Replay acknowledgement failed. Delivery may have occurred; check processing before"
              + " retrying.");
    return new ReplayResult(topic, destination, replayed, skipped);
  }

  private RecordView view(ConsumerRecord<String, String> record) {
    Map<String, List<String>> headers = new LinkedHashMap<>();
    int count = 0;
    for (var h : record.headers()) {
      if (++count > 30) break;
      String name = shortText(h.key(), 120);
      String value =
          sensitive(name)
              ? "[redacted]"
              : h.value() == null
                  ? ""
                  : shortText(new String(h.value(), StandardCharsets.UTF_8), 256);
      headers.computeIfAbsent(name, key -> new ArrayList<>()).add(value);
    }
    return new RecordView(
        record.topic(),
        record.partition(),
        record.offset(),
        shortText(record.key(), 200),
        record.timestamp(),
        headers,
        preview(record.value()));
  }

  private String preview(String payload) {
    if (payload == null) return null;
    try {
      return shortText(json.writeValueAsString(redact(json.readTree(payload), 0)), 2000);
    } catch (RuntimeException ex) {
      return shortText(payload, 2000);
    }
  }

  private Object redact(JsonNode node, int depth) {
    if (node == null || node.isNull()) return null;
    if (depth > 8) return "[truncated]";
    if (node.isObject()) {
      Map<String, Object> safe = new LinkedHashMap<>();
      int count = 0;
      for (var field : node.properties()) {
        if (++count > 50) break;
        safe.put(
            field.getKey(),
            sensitive(field.getKey()) ? "[redacted]" : redact(field.getValue(), depth + 1));
      }
      return safe;
    }
    if (node.isArray()) {
      List<Object> safe = new ArrayList<>();
      for (var child : node) {
        if (safe.size() >= 50) break;
        safe.add(redact(child, depth + 1));
      }
      return safe;
    }
    return shortText(node.isString() ? node.asString() : node.toString(), 2000);
  }

  private boolean sensitive(String name) {
    String key = name.toLowerCase(Locale.ROOT);
    return key.contains("token")
        || key.contains("password")
        || key.contains("secret")
        || key.contains("authorization")
        || key.contains("cookie")
        || key.contains("exception");
  }

  private String shortText(String text, int limit) {
    if (text == null) return null;
    return text.codePoints()
        .filter(c -> c >= 32 && c != 127 || c == '\n' || c == '\t')
        .limit(limit)
        .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
        .toString();
  }

  private DomainException unavailable() {
    return new DomainException(
        HttpStatus.SERVICE_UNAVAILABLE, "Dead-letter storage is unavailable.");
  }
}
