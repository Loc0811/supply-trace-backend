package com.supplytrace.modules.certification.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "certificate_revisions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CertificateRevision {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "certificate_id")
  private UUID certificateId;

  @Column(name = "revision_number")
  private int revisionNumber;

  @Column(name = "number")
  private String number;

  @Column(name = "name")
  private String name;

  @Column(name = "issuer")
  private String issuer;

  @Column(name = "scope_description")
  private String scopeDescription;

  @Column(name = "valid_from")
  private LocalDate validFrom;

  @Column(name = "valid_until")
  private LocalDate validUntil;

  @Column(name = "file_id")
  private UUID fileId;

  @Column(name = "review_status")
  private String reviewStatus;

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

  public CertificateRevision(
      UUID cert,
      int revision,
      String number,
      String name,
      String issuer,
      String scope,
      LocalDate from,
      LocalDate until,
      UUID file,
      String status,
      UUID actor) {
    id = UUID.randomUUID();
    certificateId = cert;
    revisionNumber = revision;
    this.number = number;
    this.name = name;
    this.issuer = issuer;
    scopeDescription = scope;
    validFrom = from;
    validUntil = until;
    fileId = file;
    reviewStatus = status;
    submittedBy = actor;
  }

  public void submit(UUID actor) {
    reviewStatus = "SUBMITTED";
    submittedBy = actor;
  }

  public void unpublish() {
    published = false;
  }

  public void review(boolean approve, UUID actor, String note) {
    reviewStatus = approve ? "APPROVED" : "REJECTED";
    published = approve;
    reviewedBy = actor;
    reviewedAt = Instant.now();
    reviewNote = note;
  }
}
