package com.supplytrace.modules.transport.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "transport_awards")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransportAward {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "trip_id")
  private UUID tripId;

  @Column(name = "transporter_company_id")
  private UUID transporterCompanyId;

  @Column(name = "bid_id")
  private UUID bidId;

  @Column(name = "bid_revision_id")
  private UUID bidRevisionId;

  @Column(name = "invitation_id")
  private UUID invitationId;

  @Column(name = "trip_price")
  private java.math.BigDecimal tripPrice;

  @Column(name = "status")
  private String status;

  @Column(name = "selected_by")
  private UUID selectedBy;

  @Column(name = "selected_at")
  private Instant selectedAt;

  @Column(name = "revoked_by")
  private UUID revokedBy;

  @Column(name = "revoked_at")
  private Instant revokedAt;

  @Column(name = "revocation_reason")
  private String revocationReason;

  public TransportAward(
      UUID trip,
      UUID company,
      UUID bid,
      UUID revision,
      UUID invitation,
      java.math.BigDecimal price,
      UUID actor,
      Instant now) {
    id = UUID.randomUUID();
    tripId = trip;
    transporterCompanyId = company;
    bidId = bid;
    bidRevisionId = revision;
    invitationId = invitation;
    tripPrice = price;
    selectedBy = actor;
    selectedAt = now;
    status = "ACTIVE";
  }

  public void revoke(UUID actor, Instant now, String reason) {
    status = "REVOKED";
    revokedBy = actor;
    revokedAt = now;
    revocationReason = reason;
  }
}
