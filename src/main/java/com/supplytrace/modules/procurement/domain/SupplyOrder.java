package com.supplytrace.modules.procurement.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "supply_orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SupplyOrder {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "workspace_id")
  private UUID workspaceId;

  @Column(name = "workspace_product_id")
  private UUID workspaceProductId;

  @Column(name = "code")
  private String code;

  @Column(name = "selection_method")
  private String selectionMethod;

  @Column(name = "shipping_responsibility")
  private String shippingResponsibility;

  @Column(name = "requested_quantity")
  private java.math.BigDecimal requestedQuantity;

  @Column(name = "unit_id")
  private UUID unitId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "product_snapshot")
  private String productSnapshot;

  @Column(name = "bid_deadline")
  private Instant bidDeadline;

  @Column(name = "bidding_closed_at")
  private Instant biddingClosedAt;

  @Column(name = "delivery_deadline")
  private Instant deliveryDeadline;

  @Column(name = "status")
  private String status;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "published_at")
  private Instant publishedAt;

  @Version
  @Column(name = "version")
  private Long version;

  public SupplyOrder(
      UUID workspace,
      UUID product,
      String code,
      String method,
      String shipping,
      java.math.BigDecimal quantity,
      UUID unit,
      Instant bid,
      Instant delivery,
      UUID actor,
      Instant now) {
    id = UUID.randomUUID();
    workspaceId = workspace;
    workspaceProductId = product;
    this.code = code;
    selectionMethod = method;
    shippingResponsibility = shipping;
    requestedQuantity = quantity;
    unitId = unit;
    bidDeadline = method.equals("DIRECT") ? null : bid;
    deliveryDeadline = delivery;
    createdBy = actor;
    createdAt = now;
    productSnapshot = "{}";
    status = "DRAFT";
  }

  public void draft(
      UUID product,
      String method,
      String shipping,
      java.math.BigDecimal quantity,
      UUID unit,
      Instant bid,
      Instant delivery) {
    if (product != null) workspaceProductId = product;
    if (method != null) selectionMethod = method;
    if (shipping != null) shippingResponsibility = shipping;
    if (quantity != null) requestedQuantity = quantity;
    if (unit != null) unitId = unit;
    if (bid != null) bidDeadline = bid;
    if (delivery != null) deliveryDeadline = delivery;
    if (selectionMethod.equals("DIRECT")) bidDeadline = null;
  }

  public void publish(UUID unit, String snapshot, Instant now) {
    unitId = unit;
    productSnapshot = snapshot;
    publishedAt = now;
    status = selectionMethod.equals("DIRECT") ? "OPEN_DIRECT" : "OPEN_FOR_BIDDING";
  }

  public void close(Instant now) {
    status = "BIDDING_CLOSED";
    biddingClosedAt = now;
  }

  public void reopen(String state, Instant deadline, Instant now) {
    status = state;
    if (state.equals("OPEN_DIRECT")) {
      selectionMethod = "DIRECT";
      bidDeadline = null;
      biddingClosedAt = null;
    } else {
      selectionMethod = "BIDDING";
      if (state.equals("OPEN_FOR_BIDDING")) bidDeadline = deadline;
      // A prior OPEN_DIRECT reopen cleared the deadline; closed bidding still requires one.
      if (state.equals("BIDDING_CLOSED") && bidDeadline == null) bidDeadline = now;
      biddingClosedAt = state.equals("BIDDING_CLOSED") ? now : null;
    }
  }

  public void awarded() {
    status = "AWARDED";
  }

  public void rescheduleDelivery(Instant delivery) {
    if (delivery != null) deliveryDeadline = delivery;
  }

  public void complete() {
    status = "COMPLETED";
  }

  public void cancel() {
    status = "CANCELLED";
  }
}
