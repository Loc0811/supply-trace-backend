package com.supplytrace.modules.certification.infrastructure;

import com.supplytrace.modules.certification.application.*;
import com.supplytrace.modules.storage.application.StorageService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.*;

@Component
@RequiredArgsConstructor
public class AiExtractionConsumer {
  private final ObjectMapper json;
  private final ExtractionJobService jobs;
  private final PdfExtractorClient extractor;
  private final StorageService storage;

  @KafkaListener(
      topics = "ai.extraction",
      groupId = "ai-extraction-worker",
      containerFactory = "aiKafkaListenerContainerFactory")
  public void consume(String payload) {
    UUID event, job, file;
    try {
      var n = json.readTree(payload);
      if (!n.path("eventType").asString().equals("CERTIFICATE_PDF_EXTRACTION_REQUESTED")
          || n.path("schemaVersion").asInt() != 1) throw new IllegalArgumentException();
      event = UUID.fromString(n.path("eventId").asString());
      job = UUID.fromString(n.path("data").path("jobId").asString());
      file = UUID.fromString(n.path("data").path("fileId").asString());
      if (!job.toString().equals(n.path("aggregateId").asString()))
        throw new IllegalArgumentException();
    } catch (Exception ex) {
      jobs.invalidEvent(fingerprint(payload));
      return;
    }
    var claim = jobs.claim(event, job, file);
    if (claim == null) return;
    try {
      byte[] pdf = storage.readBytes(file);
      var result = extractor.extract(pdf);
      jobs.complete(event, claim, result);
    } catch (RuntimeException ex) {
      String code = ex instanceof ExtractionFailure failure ? failure.code() : "AI_WORKER_FAILED";
      boolean retryable = !(ex instanceof ExtractionFailure failure) || failure.retryable();
      if (jobs.fail(event, claim, code, retryable)) throw new ExtractionFailure("AI_RETRY_PENDING");
    }
  }

  @Scheduled(fixedDelayString = "${app.ai.recovery-delay-ms:30000}")
  public void recover() {
    jobs.recoverStale();
  }

  private String fingerprint(String s) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 is required");
    }
  }
}
