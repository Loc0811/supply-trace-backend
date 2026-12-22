package com.supplytrace.modules.certification.application;

import com.supplytrace.modules.certification.api.ExtractionDtos.*;
import com.supplytrace.modules.certification.domain.DocumentExtractionJob;
import com.supplytrace.modules.certification.infrastructure.*;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.storage.application.StorageService;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class ExtractionJobService {
  private final DocumentExtractionJobRepository jobs;
  private final ExtractionEventRepository events;
  private final StorageService storage;
  private final CurrentActorProvider actors;
  private final OutboxService outbox;
  private final AuditLogService audit;
  private final tools.jackson.databind.ObjectMapper json;

  @Transactional
  public JobView create(UUID company, Request in) {
    storage.requireAvailableFile(in.fileId(), company, "application/pdf");
    var j = jobs.saveAndFlush(new DocumentExtractionJob(in.fileId(), actors.current().userId()));
    request(j);
    audit.record(
        actors.current().userId(),
        company,
        null,
        "AI_EXTRACTION_REQUESTED",
        "EXTRACTION_JOB",
        j.getId(),
        Map.of());
    return view(j);
  }

  @Transactional(readOnly = true)
  public JobView get(UUID company, UUID id) {
    var j = jobs.findById(id).orElseThrow(this::missing);
    storage.requireOwnedFile(j.getFileId(), company);
    return view(j);
  }

  @Transactional
  public Claim claim(UUID event, UUID job, UUID file) {
    if (events.processed(event)) return null;
    var found = jobs.lock(job);
    if (found.isEmpty() || !found.get().getFileId().equals(file)) {
      events.mark(event);
      outbox.enqueue(
          "EXTRACTION_JOB",
          job,
          "ai.extraction.dlt",
          "INVALID_EXTRACTION_EVENT",
          Map.of("errorCode", "INVALID_JOB_OR_FILE", "sourceEventId", event));
      return null;
    }
    var j = found.get();
    if (terminal(j)) {
      events.mark(event);
      return null;
    }
    if (j.getStatus().equals("PROCESSING")
        && j.getStartedAt().isAfter(Instant.now().minusSeconds(120))) return null;
    if (j.getAttemptCount() >= 3) {
      finishFailed(j, event, "AI_RETRY_EXHAUSTED");
      return null;
    }
    j.start();
    return new Claim(j.getId(), j.getFileId(), j.getAttemptCount());
  }

  @Transactional
  public void complete(UUID event, Claim claim, JsonNode result) {
    var j = jobs.lock(claim.jobId()).orElseThrow(this::missing);
    if (!current(j, claim)) return;
    j.complete(result);
    events.mark(event);
    outbox.enqueue(
        "EXTRACTION_JOB",
        j.getId(),
        "domain.events",
        "AI_EXTRACTION_COMPLETED",
        Map.of("jobId", j.getId(), "requestedBy", j.getRequestedBy()));
  }

  /** false means final failure was committed; true requests Kafka redelivery. */
  @Transactional
  public boolean fail(UUID event, Claim claim, String code, boolean retryable) {
    var j = jobs.lock(claim.jobId()).orElseThrow(this::missing);
    if (!current(j, claim)) return false;
    if (!retryable || j.getAttemptCount() >= 3) {
      finishFailed(j, event, code);
      return false;
    }
    j.fail(code, false);
    return true;
  }

  @Transactional
  public void recoverStale() {
    for (var candidate : jobs.stale(Instant.now().minusSeconds(120))) {
      var j = jobs.lock(candidate).orElseThrow();
      if (terminal(j)
          || (j.getStartedAt() != null
              && j.getStartedAt().isAfter(Instant.now().minusSeconds(120)))) continue;
      if (j.getAttemptCount() >= 3) {
        finishFailed(j, UUID.randomUUID(), "AI_WORKER_INTERRUPTED");
      } else {
        j.fail("AI_WORKER_INTERRUPTED", false);
        request(
            j); // Reset lease timestamp without incrementing the attempt until a worker claims it.
        // QUEUED jobs are reclaimed by Kafka; mark a timestamp via infrastructure-free domain
        // helper.
        j.queuedAt(Instant.now());
      }
    }
  }

  @Transactional
  public void invalidEvent(String fingerprint) {
    outbox.enqueue(
        "EXTRACTION_JOB",
        UUID.randomUUID(),
        "ai.extraction.dlt",
        "INVALID_EXTRACTION_EVENT",
        Map.of("errorCode", "INVALID_EVENT", "fingerprint", fingerprint));
  }

  private void finishFailed(DocumentExtractionJob j, UUID event, String code) {
    j.fail(code, true);
    events.mark(event);
    var payload =
        Map.of(
            "jobId",
            j.getId(),
            "fileId",
            j.getFileId(),
            "errorCode",
            code,
            "attemptCount",
            j.getAttemptCount(),
            "sourceEventId",
            event);
    outbox.enqueue(
        "EXTRACTION_JOB", j.getId(), "ai.extraction.dlt", "AI_EXTRACTION_FAILED", payload);
    outbox.enqueue(
        "EXTRACTION_JOB",
        j.getId(),
        "domain.events",
        "AI_EXTRACTION_FAILED",
        Map.of("jobId", j.getId(), "requestedBy", j.getRequestedBy(), "errorCode", code));
  }

  private void request(DocumentExtractionJob j) {
    outbox.enqueue(
        "EXTRACTION_JOB",
        j.getId(),
        "ai.extraction",
        "CERTIFICATE_PDF_EXTRACTION_REQUESTED",
        Map.of("jobId", j.getId(), "fileId", j.getFileId()));
  }

  private boolean terminal(DocumentExtractionJob j) {
    return Set.of("COMPLETED", "FAILED").contains(j.getStatus());
  }

  private boolean current(DocumentExtractionJob j, Claim c) {
    return j.getStatus().equals("PROCESSING") && j.getAttemptCount() == c.attempt();
  }

  private JobView view(DocumentExtractionJob j) {
    return new JobView(
        j.getId(),
        j.getFileId(),
        j.getStatus(),
        j.getResult() == null ? null : json.readTree(j.getResult()),
        j.getErrorCode(),
        j.getAttemptCount(),
        j.getCreatedAt(),
        j.getCompletedAt());
  }

  private ResourceNotFoundException missing() {
    return new ResourceNotFoundException("Extraction job was not found in this scope.");
  }

  public record Claim(UUID jobId, UUID fileId, int attempt) {}
}
