package com.supplytrace.modules.production.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

@Entity
@Table(name = "production_journal_revisions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductionJournalRevision {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "journal_id")
  private UUID journalId;

  @Column(name = "revision_number")
  private int revisionNumber;

  @Column(name = "activity_type_version_id")
  private UUID activityTypeVersionId;

  @Column(name = "occurred_at")
  private Instant occurredAt;

  @Column(name = "recorded_at")
  private Instant recordedAt;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "data")
  private String data;

  @Column(name = "status")
  private String status;

  @Column(name = "is_published")
  private boolean published;

  @Column(name = "submitted_by")
  private UUID submittedBy;

  @Column(name = "reviewed_by")
  private UUID reviewedBy;

  @Column(name = "reviewed_at")
  private Instant reviewedAt;

  @Column(name = "review_note")
  private String reviewNote;

  @Column(name = "amendment_reason")
  private String amendmentReason;

  public ProductionJournalRevision(
      UUID journal,
      int number,
      UUID type,
      Instant occurred,
      JsonNode data,
      String state,
      UUID actor,
      String reason) {
    id = UUID.randomUUID();
    journalId = journal;
    revisionNumber = number;
    activityTypeVersionId = type;
    occurredAt = occurred;
    this.data = data.toString();
    status = state;
    submittedBy = actor;
    amendmentReason = reason;
    recordedAt = Instant.now();
  }

  public void submit(UUID actor) {
    status = "SUBMITTED";
    submittedBy = actor;
  }

  public void unpublish() {
    published = false;
  }

  public void review(boolean approved, UUID actor, String note) {
    status = approved ? "APPROVED" : "REJECTED";
    published = approved;
    reviewedBy = actor;
    reviewedAt = Instant.now();
    reviewNote = note;
  }
}
