package com.supplytrace.modules.batch.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "batches")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Batch {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "order_id")
  private UUID orderId;

  @Column(name = "award_id")
  private UUID awardId;

  @Column(name = "supplier_company_id")
  private UUID supplierCompanyId;

  @Column(name = "supplier_product_id")
  private UUID supplierProductId;

  @Column(name = "production_cycle_id")
  private UUID productionCycleId;

  @Column(name = "code")
  private String code;

  @Column(name = "prepared_quantity")
  private java.math.BigDecimal preparedQuantity;

  @Column(name = "unit_id")
  private UUID unitId;

  @Column(name = "status")
  private String status;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "ready_at")
  private Instant readyAt;

  @Column(name = "cancelled_at")
  private Instant cancelledAt;

  @Version
  @Column(name = "version")
  private Long version;

  public Batch(UUID order, UUID award, UUID company, UUID product, UUID unit, Instant now) {
    id = UUID.randomUUID();
    orderId = order;
    awardId = award;
    supplierCompanyId = company;
    supplierProductId = product;
    unitId = unit;
    createdAt = now;
    code = "B-" + id.toString().replace("-", "");
    status = "PREPARING";
  }

  public void prepare(UUID cycle, java.math.BigDecimal quantity) {
    if (cycle != null) productionCycleId = cycle;
    if (quantity != null) preparedQuantity = quantity;
  }

  public void ready(Instant now) {
    status = "READY";
    readyAt = now;
  }

  public void allocate() {
    status = "ALLOCATED";
  }

  public void release() {
    status = "READY";
  }

  public void load() {
    status = "IN_TRANSIT";
  }

  public void received(boolean accepted) {
    status = accepted ? "RECEIVED" : "REJECTED_ON_DELIVERY";
  }

  public void cancel(Instant now) {
    status = "CANCELLED";
    cancelledAt = now;
  }
}
