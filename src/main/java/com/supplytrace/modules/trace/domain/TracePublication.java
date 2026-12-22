package com.supplytrace.modules.trace.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "trace_publications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TracePublication {
  @Id private UUID id;

  @Column(name = "batch_id")
  private UUID batchId;

  @Column(name = "public_token")
  private String publicToken;

  private String status;

  @Column(name = "revision_number")
  private int revisionNumber;

  @Column(name = "published_by")
  private UUID publishedBy;

  @Column(name = "published_at")
  private Instant publishedAt;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "history_snapshot")
  private String historySnapshot;

  @Column(name = "updated_at")
  private Instant updatedAt;

  public TracePublication(UUID batch, String token) {
    id = UUID.randomUUID();
    batchId = batch;
    publicToken = token;
    revisionNumber = 0;
  }

  public void publish(String snapshot, UUID actor, Instant now) {
    historySnapshot = snapshot;
    publishedBy = actor;
    publishedAt = now;
    updatedAt = now;
    status = "PUBLISHED";
    revisionNumber++;
  }

  public void status(String status, Instant now) {
    this.status = status;
    updatedAt = now;
    revisionNumber++;
  }
}
