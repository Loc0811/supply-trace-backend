package com.supplytrace.modules.procurement.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "supply_bids")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplyBid {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "supplier_company_id")
  private UUID supplierCompanyId;

  @Column(name = "supplier_product_id")
  private UUID supplierProductId;

  @Column(name = "status")
  private String status;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "withdrawn_at")
  private Instant withdrawnAt;

  public SupplyBid(UUID order, UUID company, UUID product, Instant now) {
    id = UUID.randomUUID();
    orderId = order;
    supplierCompanyId = company;
    supplierProductId = product;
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
