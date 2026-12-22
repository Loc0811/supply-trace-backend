package com.supplytrace.modules.transport.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "transport_bids")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransportBid {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "trip_id")
  private UUID tripId;

  @Column(name = "transporter_company_id")
  private UUID transporterCompanyId;

  @Column(name = "status")
  private String status;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "withdrawn_at")
  private Instant withdrawnAt;

  public TransportBid(UUID trip, UUID company, Instant now) {
    id = UUID.randomUUID();
    tripId = trip;
    transporterCompanyId = company;
    createdAt = now;
    status = "SUBMITTED";
  }

  public void submit() {
    status = "SUBMITTED";
    withdrawnAt = null;
  }

  public void withdraw(Instant now) {
    status = "WITHDRAWN";
    withdrawnAt = now;
  }

  public void select() {
    status = "SELECTED";
  }

  public void notSelected() {
    status = "NOT_SELECTED";
  }
}
