package com.supplytrace.shared.outbox;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.slf4j.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(name = "app.outbox.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxPoller {
  private static final Logger log = LoggerFactory.getLogger(OutboxPoller.class);
  private final JdbcTemplate jdbc;
  private final KafkaTemplate<Object, Object> kafka;
  private final TransactionTemplate tx;

  public OutboxPoller(
      JdbcTemplate jdbc, KafkaTemplate<Object, Object> kafka, PlatformTransactionManager manager) {
    this.jdbc = jdbc;
    this.kafka = kafka;
    tx = new TransactionTemplate(manager);
  }

  private record Claimed(
      long seq, UUID aggregate, String topic, String payload, int attempt, Instant lease) {}

  @Scheduled(fixedDelayString = "${app.outbox.poll-delay-ms:1000}")
  public void publish() {
    // Claim one row at a time: no 50-row batch waits behind a broker call until its leases expire.
    for (int i = 0; i < 50; i++) {
      Claimed event =
          tx.execute(
              s -> {
                var rows =
                    jdbc.query(
                        """
                        SELECT * FROM outbox_events
                        WHERE (status = 'PENDING' AND available_at <= CURRENT_TIMESTAMP)
                        OR (status = 'PROCESSING' AND locked_until < CURRENT_TIMESTAMP)
                        ORDER BY seq_id ASC LIMIT 1 FOR UPDATE SKIP LOCKED
                        """,
                        (r, n) ->
                            new Claimed(
                                r.getLong("seq_id"),
                                r.getObject("aggregate_id", UUID.class),
                                r.getString("topic"),
                                r.getString("payload"),
                                r.getInt("attempt_count"),
                                null));
                if (rows.isEmpty()) return null;
                var row = rows.getFirst();
                Instant lease = Instant.now().plusSeconds(30);
                jdbc.update(
                    "update outbox_events set status='PROCESSING',locked_until=? where seq_id=?",
                    java.sql.Timestamp.from(lease),
                    row.seq());
                return new Claimed(
                    row.seq(), row.aggregate(), row.topic(), row.payload(), row.attempt(), lease);
              });
      if (event == null) return;
      try {
        kafka
            .send(event.topic(), event.aggregate().toString(), event.payload())
            .get(10, TimeUnit.SECONDS);
        tx.executeWithoutResult(
            s ->
                jdbc.update(
                    "update outbox_events set"
                        + " status='PUBLISHED',published_at=current_timestamp,locked_until=null"
                        + " where seq_id=? and status='PROCESSING' and locked_until=?",
                    event.seq(),
                    java.sql.Timestamp.from(event.lease())));
      } catch (Exception ex) {
        if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
        int attempt = event.attempt() + 1;
        long seconds = Math.min(300, 1L << Math.min(attempt, 8));
        tx.executeWithoutResult(
            s ->
                jdbc.update(
                    "update outbox_events set"
                        + " status=?,attempt_count=?,available_at=current_timestamp+(? * interval"
                        + " '1 second'),locked_until=null,last_error_code='KAFKA_PUBLISH_FAILED'"
                        + " where seq_id=? and status='PROCESSING' and locked_until=?",
                    attempt >= 5 ? "FAILED" : "PENDING",
                    attempt,
                    seconds,
                    event.seq(),
                    java.sql.Timestamp.from(event.lease())));
        log.warn(
            "Outbox publication failed for event sequence {}; attempt {}", event.seq(), attempt);
        if (Thread.currentThread().isInterrupted()) return;
      }
    }
  }
}
