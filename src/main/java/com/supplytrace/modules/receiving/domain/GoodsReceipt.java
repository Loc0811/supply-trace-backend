package com.supplytrace.modules.receiving.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "goods_receipts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GoodsReceipt {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "batch_id")
  private UUID batchId;

  @Column(name = "trip_batch_id")
  private UUID tripBatchId;

  @Column(name = "workspace_id")
  private UUID workspaceId;

  @Column(name = "expected_quantity")
  private java.math.BigDecimal expectedQuantity;

  @Column(name = "received_quantity")
  private java.math.BigDecimal receivedQuantity;

  @Column(name = "unit_id")
  private UUID unitId;

  @Column(name = "received_by")
  private UUID receivedBy;

  @Column(name = "received_at")
  private Instant receivedAt;

  @Column(name = "note")
  private String note;

  // creation_transaction_id is deliberately NOT mapped: PostgreSQL owns its xid8 default.
  public GoodsReceipt(
      UUID batch,
      UUID cargo,
      UUID workspace,
      java.math.BigDecimal expected,
      java.math.BigDecimal received,
      UUID unit,
      UUID actor,
      Instant now,
      String note) {
    id = UUID.randomUUID();
    batchId = batch;
    tripBatchId = cargo;
    workspaceId = workspace;
    expectedQuantity = expected;
    receivedQuantity = received;
    unitId = unit;
    receivedBy = actor;
    receivedAt = now;
    this.note = note;
  }
}
