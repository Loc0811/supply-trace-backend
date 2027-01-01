package com.supplytrace.modules.certification.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "certificates")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Certificate {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "company_id")
  private UUID companyId;

  @Column(name = "scope", nullable = false, updatable = false)
  private String scope;

  @Column(name = "status")
  private String status;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "revoked_at")
  private Instant revokedAt;

  @Column(name = "revocation_reason")
  private String revocationReason;

  public Certificate(UUID company, UUID actor, String scope) {
    id = UUID.randomUUID();
    companyId = company;
    this.scope = scope;
    status = "ACTIVE";
    createdBy = actor;
    createdAt = Instant.now();
  }

  public void revoke(String reason) {
    status = "REVOKED";
    revocationReason = reason;
    revokedAt = Instant.now();
  }
}
