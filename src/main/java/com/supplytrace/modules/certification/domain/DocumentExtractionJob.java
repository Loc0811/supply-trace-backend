package com.supplytrace.modules.certification.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

@Entity
@Table(name = "document_extraction_jobs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DocumentExtractionJob {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "file_id")
  private UUID fileId;

  @Column(name = "requested_by")
  private UUID requestedBy;

  @Column(name = "status")
  private String status;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "result")
  private String result;

  @Column(name = "error_code")
  private String errorCode;

  @Column(name = "attempt_count")
  private int attemptCount;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "started_at")
  private Instant startedAt;

  @Column(name = "completed_at")
  private Instant completedAt;

  public DocumentExtractionJob(UUID file, UUID actor) {
    id = UUID.randomUUID();
    fileId = file;
    requestedBy = actor;
    status = "QUEUED";
    createdAt = Instant.now();
  }

  public void queuedAt(Instant now) {
    startedAt = now;
  }

  public void start() {
    status = "PROCESSING";
    attemptCount++;
    startedAt = Instant.now();
    errorCode = null;
  }

  public void complete(JsonNode data) {
    status = "COMPLETED";
    result = data.toString();
    errorCode = null;
    completedAt = Instant.now();
  }

  public void fail(String code, boolean terminal) {
    status = terminal ? "FAILED" : "QUEUED";
    errorCode = code;
    if (terminal) completedAt = Instant.now();
  }
}
