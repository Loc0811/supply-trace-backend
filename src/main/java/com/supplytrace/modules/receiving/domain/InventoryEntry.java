package com.supplytrace.modules.receiving.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "inventory_entries")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InventoryEntry {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "workspace_id")
  private UUID workspaceId;

  @Column(name = "workspace_product_id")
  private UUID workspaceProductId;

  @Column(name = "batch_id")
  private UUID batchId;

  @Column(name = "receipt_id")
  private UUID receiptId;

  @Column(name = "quantity")
  private java.math.BigDecimal quantity;

  @Column(name = "unit_id")
  private UUID unitId;

  @Column(name = "recorded_at")
  private Instant recordedAt;

  public InventoryEntry(
      UUID workspace,
      UUID product,
      UUID batch,
      UUID receipt,
      java.math.BigDecimal quantity,
      UUID unit,
      Instant now) {
    id = UUID.randomUUID();
    workspaceId = workspace;
    workspaceProductId = product;
    batchId = batch;
    receiptId = receipt;
    this.quantity = quantity;
    unitId = unit;
    recordedAt = now;
  }
}
