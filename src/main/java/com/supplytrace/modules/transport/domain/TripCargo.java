package com.supplytrace.modules.transport.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "trip_batches")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TripCargo {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "trip_id")
  private UUID tripId;

  @Column(name = "pickup_supplier_company_id")
  private UUID pickupSupplierCompanyId;

  @Column(name = "stop_id")
  private UUID stopId;

  @Column(name = "batch_id")
  private UUID batchId;

  @Column(name = "transport_weight_kg")
  private java.math.BigDecimal transportWeightKg;

  @Column(name = "status")
  private String status;

  @Column(name = "allocated_at")
  private Instant allocatedAt;

  @Column(name = "loaded_at")
  private Instant loadedAt;

  @Column(name = "unloaded_at")
  private Instant unloadedAt;

  @Column(name = "released_at")
  private Instant releasedAt;

  public TripCargo(
      UUID trip, UUID supplier, UUID stop, UUID batch, java.math.BigDecimal weight, Instant now) {
    id = UUID.randomUUID();
    tripId = trip;
    pickupSupplierCompanyId = supplier;
    stopId = stop;
    batchId = batch;
    transportWeightKg = weight;
    status = "ALLOCATED";
    allocatedAt = now;
  }

  public void release(Instant now) {
    status = "RELEASED";
    releasedAt = now;
  }

  public void load(Instant now) {
    status = "LOADED";
    loadedAt = now;
  }

  public void deliver(Instant now) {
    status = "DELIVERED";
    unloadedAt = now;
  }
}
