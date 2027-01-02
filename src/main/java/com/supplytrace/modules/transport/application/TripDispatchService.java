package com.supplytrace.modules.transport.application;

import com.supplytrace.modules.access.application.*;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.transport.api.TripDtos.Assignment;
import com.supplytrace.modules.transport.domain.*;
import com.supplytrace.modules.transport.infrastructure.*;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import com.supplytrace.shared.persistence.SearchQuery;
import com.supplytrace.shared.persistence.SearchQueryRepository;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class TripDispatchService {
  private final SearchQueryRepository searches;
  private final TripLockService locks;
  private final com.supplytrace.modules.realtime.application.ConnectionRevocations revocations;
  private final TripAssignmentRepository assignments;
  private final VehicleRepository vehicles;
  private final DispatchRepository dispatch;
  private final TransportOperations operations;
  private final AuthorizationService authz;
  private final TripAccessEvaluator access;
  private final CurrentActorProvider actors;
  private final TripEventService events;
  private final AuditLogService audit;
  private final OutboxService outbox;

  public record View(
      UUID id,
      UUID tripId,
      UUID vehicleId,
      UUID driverMembershipId,
      Instant assignedAt,
      Instant endedAt) {}

  @Transactional
  public View assign(UUID id, Assignment in) {
    var t = locks.lock(id);
    authz.require(access.canDispatchTrip(id));
    if (!Set.of("CARRIER_ASSIGNED", "IN_TRANSIT").contains(t.getStatus()))
      throw new ConflictException("Trip cannot be dispatched in this state.");
    validate(t, in.vehicleId(), in.driverMembershipId());
    Instant now = operations.now();
    var previous = assignments.findByTripIdAndEndedAtIsNull(id);
    previous.ifPresent(a -> a.end(now));
    assignments.flush();
    var a =
        assignments.saveAndFlush(
            new TripAssignment(
                id,
                t.getCarrierCompanyId(),
                in.vehicleId(),
                in.driverMembershipId(),
                actors.current().userId(),
                now));
    if (t.getStatus().equals("IN_TRANSIT"))
      events.record(
          id,
          "DRIVER_CHANGED",
          null,
          null,
          now,
          null,
          actors.current().userId(),
          "Active vehicle/driver assignment replaced.");
    audit.record(
        actors.current().userId(),
        t.getCarrierCompanyId(),
        null,
        "TRIP_ASSIGNED",
        "TRIP",
        id,
        Map.of("assignmentId", a.getId()));
    outbox.enqueue(
        "TRIP",
        id,
        "domain.events",
        "TRIP_ASSIGNED",
        Map.of("tripId", id, "assignmentId", a.getId()));
    revocations.changed();
    return view(a);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public TripAssignment validateCurrent(Trip t) {
    var a =
        assignments
            .findByTripIdAndEndedAtIsNull(t.getId())
            .orElseThrow(() -> new BusinessRuleException("Trip requires an active assignment."));
    validate(t, a.getVehicleId(), a.getDriverMembershipId());
    return a;
  }

  private void validate(Trip t, UUID vehicle, UUID driver) {
    var v =
        vehicles
            .lock(vehicle)
            .filter(
                x ->
                    x.getCompanyId().equals(t.getCarrierCompanyId())
                        && x.getStatus().equals("ACTIVE"))
            .orElseThrow(
                () -> new BusinessRuleException("Vehicle must be active and belong to carrier."));
    UUID user = dispatch.lockDriver(driver, t.getCarrierCompanyId());
    if (!authz.userCanCompany(user, t.getCarrierCompanyId(), "COMPANY:transport.drive"))
      throw new BusinessRuleException("Assigned employee requires COMPANY:transport.drive.");
    if (v.getCapacityKg() != null
        && (operations.missingWeight(t.getId())
            || operations.totalWeight(t.getId()).compareTo(v.getCapacityKg()) > 0))
      throw new BusinessRuleException(
          "Declared cargo exceeds vehicle capacity or has missing weight.");
    if (dispatch.busy(t.getId(), vehicle, driver))
      throw new ConflictException("Vehicle or driver is already running another trip.");
  }

  @Transactional(readOnly = true, timeout = 5)
  public List<View> history(UUID id) {
    return searches
        .window(
            TripAssignment.class,
            new SearchQuery(" from trip_assignments a", "a", "a.assigned_at desc,a.id desc")
                .and("a.trip_id=:trip", "trip", id),
            200)
        .stream()
        .map(this::view)
        .toList();
  }

  private View view(TripAssignment a) {
    return new View(
        a.getId(),
        a.getTripId(),
        a.getVehicleId(),
        a.getDriverMembershipId(),
        a.getAssignedAt(),
        a.getEndedAt());
  }
}
