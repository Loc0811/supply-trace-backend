package com.supplytrace.modules.procurement.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "supply_awards")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplyAward {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "supplier_company_id")
  private UUID supplierCompanyId;

  @Column(name = "supplier_product_id")
  private UUID supplierProductId;

  @Column(name = "bid_id")
  private UUID bidId;

  @Column(name = "bid_revision_id")
  private UUID bidRevisionId;

  @Column(name = "invitation_id")
  private UUID invitationId;

  @Column(name = "unit_price")
  private java.math.BigDecimal unitPrice;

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

  public SupplyAward(
      UUID order,
      UUID company,
      UUID product,
      UUID bid,
      UUID revision,
      UUID invitation,
      java.math.BigDecimal price,
      UUID actor,
      Instant now) {
    id = UUID.randomUUID();
    orderId = order;
    supplierCompanyId = company;
    supplierProductId = product;
    bidId = bid;
    bidRevisionId = revision;
    invitationId = invitation;
    unitPrice = price;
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
