package com.supplytrace.modules.transport.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "trips")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Trip {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "organizer_company_id")
  private UUID organizerCompanyId;

  @Column(name = "pickup_supplier_company_id")
  private UUID pickupSupplierCompanyId;

  @Column(name = "carrier_company_id")
  private UUID carrierCompanyId;

  @Column(name = "code")
  private String code;

  @Column(name = "pickup_location_id")
  private UUID pickupLocationId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "pickup_snapshot")
  private String pickupSnapshot;

  @Column(name = "selection_method")
  private String selectionMethod;

  @Column(name = "bid_deadline")
  private Instant bidDeadline;

  @Column(name = "bidding_closed_at")
  private Instant biddingClosedAt;

  @Column(name = "status")
  private String status;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "started_at")
  private Instant startedAt;

  @Column(name = "completed_at")
  private Instant completedAt;

  @Version
  @Column(name = "version")
  private Long version;

  public Trip(
      UUID organizer,
      UUID supplier,
      UUID location,
      String method,
      Instant deadline,
      UUID actor,
      Instant now) {
    id = UUID.randomUUID();
    organizerCompanyId = organizer;
    pickupSupplierCompanyId = supplier;
    pickupLocationId = location;
    selectionMethod = method;
    bidDeadline = "BIDDING".equals(method) ? deadline : null;
    createdBy = actor;
    createdAt = now;
    status = "DRAFT";
    pickupSnapshot = "{}";
    code = "T-" + id.toString().replace("-", "");
  }

  public void manifest(String snapshot) {
    snapshot(snapshot);
    status = "MANIFEST_LOCKED";
  }

  public void snapshot(String snapshot) {
    pickupSnapshot = snapshot;
  }

  public void direct() {
    selectionMethod = "DIRECT";
    bidDeadline = null;
    biddingClosedAt = null;
    status = "OPEN_DIRECT";
  }

  public void bidding(Instant deadline) {
    selectionMethod = "BIDDING";
    bidDeadline = deadline;
    biddingClosedAt = null;
    status = "OPEN_FOR_BIDDING";
  }

  public void close(Instant now) {
    status = "BIDDING_CLOSED";
    biddingClosedAt = now;
  }

  public void internal(UUID company) {
    selectionMethod = "INTERNAL";
    bidDeadline = null;
    biddingClosedAt = null;
    carrierCompanyId = company;
    status = "CARRIER_ASSIGNED";
  }

  public void carrier(UUID company) {
    carrierCompanyId = company;
    status = "CARRIER_ASSIGNED";
  }

  public void reopen(String mode, Instant deadline, Instant now) {
    carrierCompanyId = null;
    if (mode.equals("OPEN_DIRECT")) direct();
    else if (mode.equals("OPEN_FOR_BIDDING")) bidding(deadline);
    else {
      selectionMethod = "BIDDING";
      if (bidDeadline == null) bidDeadline = now;
      close(now);
    }
  }

  public void start(Instant now) {
    status = "IN_TRANSIT";
    startedAt = now;
  }

  public void complete(Instant now) {
    status = "COMPLETED";
    completedAt = now;
  }

  public void cancel() {
    status = "CANCELLED";
    carrierCompanyId = null;
  }
}
