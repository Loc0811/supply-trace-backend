package com.supplytrace.modules.procurement.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "supply_bid_revisions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplyBidRevision {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "bid_id")
  private UUID bidId;

  @Column(name = "revision_number")
  private int revisionNumber;

  @Column(name = "unit_price")
  private java.math.BigDecimal unitPrice;

  @Column(name = "is_current")
  private boolean current;

  @Column(name = "submitted_by")
  private UUID submittedBy;

  @Column(name = "submitted_at")
  private Instant submittedAt;

  public SupplyBidRevision(
      UUID bid, int version, java.math.BigDecimal price, UUID actor, Instant now) {
    id = UUID.randomUUID();
    bidId = bid;
    revisionNumber = version;
    unitPrice = price;
    submittedBy = actor;
    submittedAt = now;
    current = true;
  }

  public void supersede() {
    current = false;
  }
}
