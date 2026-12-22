package com.supplytrace.modules.transport.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "transport_invitations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransportInvitation {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "trip_id")
  private UUID tripId;

  @Column(name = "transporter_company_id")
  private UUID transporterCompanyId;

  @Column(name = "offered_price")
  private java.math.BigDecimal offeredPrice;

  @Column(name = "status")
  private String status;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "expires_at")
  private Instant expiresAt;

  @Column(name = "responded_at")
  private Instant respondedAt;

  public TransportInvitation(
      UUID trip,
      UUID company,
      java.math.BigDecimal price,
      Instant expires,
      UUID actor,
      Instant now) {
    id = UUID.randomUUID();
    tripId = trip;
    transporterCompanyId = company;
    offeredPrice = price;
    expiresAt = expires;
    createdBy = actor;
    createdAt = now;
    status = "PENDING";
  }

  public void respond(String s, Instant now) {
    status = s;
    respondedAt = now;
  }
}
