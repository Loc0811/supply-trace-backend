package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.api.GpsDtos.Envelope;
import com.supplytrace.modules.transport.api.GpsDtos.Sample;
import com.supplytrace.modules.transport.application.GpsProcessingService;
import com.supplytrace.shared.exception.BusinessRuleException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class GpsTelemetryConsumer {
  private final ObjectMapper json;
  private final GpsProcessingService processing;

  @KafkaListener(
      topics = "gps.telemetry",
      groupId = "gps-telemetry-worker",
      containerFactory = "gpsKafkaListenerContainerFactory")
  public void consume(String payload, Acknowledgment ack) {
    Envelope envelope;
    try {
      envelope = json.readValue(payload, Envelope.class);
      processing.validate(envelope);
    } catch (tools.jackson.core.JacksonException | BusinessRuleException ex) {
      processing.invalid("INVALID_GPS_ENVELOPE", fingerprint(payload));
      ack.acknowledge();
      return;
    }
    var ordered =
        envelope.samples().stream()
            .sorted(Comparator.comparing(Sample::occurredAt).thenComparing(Sample::sampleId))
            .toList();
    for (var sample : ordered) processing.process(envelope, sample);
    ack.acknowledge();
  }

  private String fingerprint(String s) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 required");
    }
  }
}
