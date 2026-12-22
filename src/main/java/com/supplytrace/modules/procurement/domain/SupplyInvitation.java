package com.supplytrace.modules.procurement.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "supply_invitations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplyInvitation {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "supplier_company_id")
  private UUID supplierCompanyId;

  @Column(name = "supplier_product_id")
  private UUID supplierProductId;

  @Column(name = "offered_unit_price")
  private java.math.BigDecimal offeredUnitPrice;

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

  public SupplyInvitation(
      UUID order,
      UUID company,
      UUID product,
      java.math.BigDecimal price,
      Instant expires,
      UUID actor,
      Instant now) {
    id = UUID.randomUUID();
    orderId = order;
    supplierCompanyId = company;
    supplierProductId = product;
    offeredUnitPrice = price;
    expiresAt = expires;
    createdBy = actor;
    createdAt = now;
    status = "PENDING";
  }

  public void respond(String state, Instant now) {
    status = state;
    respondedAt = now;
  }
}
