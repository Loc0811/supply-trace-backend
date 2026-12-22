package com.supplytrace.modules.transport.application;

import com.supplytrace.modules.batch.application.BatchTransportService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.procurement.application.ProcurementTransportService;
import com.supplytrace.modules.transport.infrastructure.*;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class TransportReceivingService {
  private final TripLockService locks;
  private final com.supplytrace.modules.realtime.application.ConnectionRevocations revocations;
  private final TripRepository trips;
  private final TripStopRepository stops;
  private final TripCargoRepository cargo;
  private final TransportOperations operations;
  private final BatchTransportService batches;
  private final ProcurementTransportService procurement;
  private final TripEventService events;
  private final CurrentActorProvider actors;
  private final OutboxService outbox;

  public record Context(
      UUID tripId,
      UUID stopId,
      UUID cargoId,
      UUID batchId,
      UUID orderId,
      UUID workspaceId,
      UUID workspaceOwnerCompanyId,
      UUID workspaceProductId,
      UUID unitId,
      BigDecimal expectedQuantity) {}

  @Transactional(propagation = Propagation.MANDATORY)
  public Context lock(UUID workspace, UUID batch) {
    if (!operations.workspaceForReceipt(batch).equals(workspace))
      throw new ResourceNotFoundException("Batch was not found in this workspace.");
    UUID trip = operations.tripForBatch(batch);
    var t = locks.lock(trip, batch, null, workspace);
    operations.requireActiveWorkspace(workspace);
    if (!t.getStatus().equals("IN_TRANSIT"))
      throw new BusinessRuleException("Trip is not in transit.");
    var c =
        cargo
            .findByBatchIdAndReleasedAtIsNull(batch)
            .orElseThrow(() -> new BusinessRuleException("Batch has no live cargo."));
    if (!c.getTripId().equals(trip))
      throw new ConflictException("Batch allocation changed; retry.");
    var stop =
        stops
            .lock(c.getStopId())
            .filter(s -> s.getTripId().equals(trip) && s.getWorkspaceId().equals(workspace))
            .orElseThrow(
                () -> new ResourceNotFoundException("Destination does not belong to workspace."));
    var b = batches.lock(batch);
    cargo.lock(c.getId()).orElseThrow();
    if (!b.status().equals("IN_TRANSIT") || !c.getStatus().equals("LOADED"))
      throw new ConflictException("Cargo is not loaded/in transit or has already been received.");
    var order = procurement.context(b.orderId());
    if (!order.status().equals("AWARDED")) throw new ConflictException("Order is not awarded.");
    return new Context(
        trip,
        stop.getId(),
        c.getId(),
        batch,
        b.orderId(),
        workspace,
        operations.workspaceOwner(workspace),
        order.productId(),
        b.unitId(),
        b.preparedQuantity());
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Instant now() {
    return operations.now();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void finish(Context c, BigDecimal received) {
    Instant now = operations.now();
    revocations.changed();
    var allocation = cargo.findById(c.cargoId()).orElseThrow();
    allocation.deliver(now);
    cargo.flush();
    batches.receive(c.batchId(), received);
    procurement.complete(c.orderId());
    boolean remaining = operations.undelivered(c.stopId());
    if (!remaining) {
      var stop = stops.findById(c.stopId()).orElseThrow();
      stop.complete(now);
      stops.flush();
      outbox.enqueue(
          "TRIP",
          c.tripId(),
          "domain.events",
          "TRIP_STOP_COMPLETED",
          Map.of("tripId", c.tripId(), "stopId", c.stopId(), "workspaceId", c.workspaceId()));
    }
    boolean stopsRemaining = operations.uncompletedStops(c.tripId());
    if (!stopsRemaining) {
      var trip = trips.findById(c.tripId()).orElseThrow();
      trip.complete(now);
      operations.closeAssignments(c.tripId(), now);
      events.record(
          c.tripId(),
          "COMPLETED",
          null,
          null,
          now,
          null,
          actors.current().userId(),
          "All cargo receipts have been confirmed.");
      outbox.enqueue(
          "TRIP", c.tripId(), "domain.events", "TRIP_COMPLETED", Map.of("tripId", c.tripId()));
    }
  }
}
