package com.supplytrace.modules.transport.application;

import com.supplytrace.modules.access.application.*;
import com.supplytrace.modules.batch.application.BatchTransportService;
import com.supplytrace.modules.catalog.application.CatalogService;
import com.supplytrace.modules.catalog.domain.Location;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.transport.api.TripDtos.*;
import com.supplytrace.modules.transport.domain.*;
import com.supplytrace.modules.transport.infrastructure.*;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class TripManifestService {
  private final TripRepository trips;
  private final TripStopRepository stops;
  private final TripCargoRepository cargo;
  private final TripLockService locks;
  private final TransportOperations operations;
  private final BatchTransportService batches;
  private final CatalogService catalog;
  private final AuthorizationService authz;
  private final TripAccessEvaluator access;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final OutboxService outbox;
  private final ObjectMapper json;

  @Transactional
  public View create(Create in) {
    UUID organizer = authz.company().companyId();
    boolean supply = authz.canCompany(organizer, "COMPANY:supply_trip.manage"),
        pickup = authz.canCompany(organizer, "COMPANY:pickup_trip.manage");
    authz.require(in.pickupSupplierCompanyId().equals(organizer) ? supply || pickup : pickup);
    var cs = new TreeSet<UUID>(Set.of(organizer));
    cs.add(in.pickupSupplierCompanyId());
    cs.forEach(operations::lockCompany);
    cs.forEach(operations::requireActiveCompany);
    operations.bundle(in.pickupSupplierCompanyId(), "SUPPLY");
    var location = catalog.requireLocation(in.pickupLocationId(), in.pickupSupplierCompanyId());
    if ("BIDDING".equals(in.selectionMethod())
        && (in.bidDeadline() == null || !in.bidDeadline().isAfter(operations.now())))
      throw new BusinessRuleException("BIDDING creation requires a future bidDeadline.");
    var t =
        new Trip(
            organizer,
            in.pickupSupplierCompanyId(),
            in.pickupLocationId(),
            in.selectionMethod(),
            in.bidDeadline(),
            actors.current().userId(),
            operations.now());
    t.snapshot(snapshot(location));
    trips.saveAndFlush(t);
    record(t, "TRIP_CREATED");
    return view(t, null);
  }

  @Transactional
  public StopView addStop(UUID id, Stop in) {
    var t = locks.lockReferences(id, null, null, in.workspaceId());
    authz.require(access.canManageTrip(id));
    state(t, "DRAFT");
    operations.requireActiveWorkspace(in.workspaceId());
    UUID owner = operations.workspaceOwner(in.workspaceId());
    operations.requireActiveCompany(owner);
    var location = catalog.requireLocation(in.destinationLocationId(), owner);
    if (location.getWorkspaceId() != null && !location.getWorkspaceId().equals(in.workspaceId()))
      throw new BusinessRuleException("Destination location belongs to a different workspace.");
    var activeStops =
        stops.findByTripIdOrderBySequenceNumberAsc(id).stream()
            .filter(s -> !s.getStatus().equals("CANCELLED"))
            .toList();
    if (in.sequenceNumber() != null
        && activeStops.stream().anyMatch(s -> s.getSequenceNumber() == in.sequenceNumber()))
      throw new ConflictException("Stop sequence number already exists in this trip.");
    int sequence =
        in.sequenceNumber() == null
            ? activeStops.stream().mapToInt(TripStop::getSequenceNumber).max().orElse(0) + 1
            : in.sequenceNumber();
    var s = new TripStop(id, sequence, in.workspaceId(), in.destinationLocationId());
    s.snapshot(snapshot(location));
    stops.saveAndFlush(s);
    record(t, "TRIP_STOP_ADDED");
    return stopView(s);
  }

  @Transactional
  public View reorderStops(UUID id, StopOrder in) {
    var t = locks.lockReferences(id);
    authz.require(access.canManageTrip(id));
    state(t, "DRAFT");
    var activeStops = lockPendingStops(id);
    var requested = new HashSet<>(in.stopIds());
    if (requested.size() != in.stopIds().size())
      throw new BusinessRuleException("Stop IDs must not contain duplicates.");
    var byId = new HashMap<UUID, TripStop>();
    activeStops.forEach(stop -> byId.put(stop.getId(), stop));
    if (!requested.equals(byId.keySet()))
      throw new ConflictException("Stop list changed; reload and reorder again.");
    reorder(in.stopIds().stream().map(byId::get).toList());
    record(t, "TRIP_STOPS_REORDERED");
    return view(t, null);
  }

  @Transactional
  public void removeStop(UUID id, UUID stopId) {
    var t = locks.lockReferences(id);
    authz.require(access.canManageTrip(id));
    state(t, "DRAFT");
    var s =
        stops
            .lock(stopId)
            .filter(stop -> stop.getTripId().equals(id))
            .orElseThrow(() -> new ResourceNotFoundException("Stop was not found in this trip."));
    if (s.getStatus().equals("CANCELLED"))
      throw new ConflictException("Stop is already cancelled.");
    var remaining =
        lockPendingStops(id).stream().filter(stop -> !stop.getId().equals(stopId)).toList();
    var cc = cargo.findByStopIdAndReleasedAtIsNull(stopId);
    for (UUID batch : cc.stream().map(TripCargo::getBatchId).sorted().toList()) batches.lock(batch);
    Instant now = operations.now();
    for (var c : cc) {
      cargo.lock(c.getId()).orElseThrow();
      c.release(now);
      batches.release(c.getBatchId());
    }
    cargo.flush();
    if (!cargo.existsByStopId(stopId)) stops.delete(s);
    else s.cancel();
    // Apply deletion/cancellation before reusing its sequence number.
    stops.flush();
    reorder(remaining);
    record(t, "TRIP_STOP_REMOVED");
  }

  private List<TripStop> lockPendingStops(UUID id) {
    var pending =
        stops.findByTripIdOrderBySequenceNumberAsc(id).stream()
            .filter(stop -> stop.getStatus().equals("PENDING"))
            .toList();
    for (var stop : pending) stops.lock(stop.getId()).orElseThrow();
    return pending;
  }

  private void reorder(List<TripStop> ordered) {
    if (ordered.isEmpty()) return;
    long maxSequence = ordered.stream().mapToInt(TripStop::getSequenceNumber).max().orElse(0);
    long offset = maxSequence + ordered.size() + 1L;
    if (offset + ordered.size() > Integer.MAX_VALUE)
      throw new BusinessRuleException("Stop sequence numbers are too large to reorder.");
    for (int index = 0; index < ordered.size(); index++)
      ordered.get(index).reorder((int) (offset + index + 1));
    stops.flush();
    for (int index = 0; index < ordered.size(); index++) ordered.get(index).reorder(index + 1);
    stops.flush();
  }

  @Transactional
  public CargoView addCargo(UUID id, Cargo in) {
    var t = locks.lockReferences(id, in.batchId(), null, null);
    authz.require(access.canManageTrip(id));
    state(t, "DRAFT");
    var stop =
        stops
            .lock(in.stopId())
            .filter(s -> s.getTripId().equals(id))
            .orElseThrow(() -> new ResourceNotFoundException("Stop was not found in this trip."));
    if (!stop.getStatus().equals("PENDING"))
      throw new ConflictException("Cargo can only be added to a pending stop.");
    var b = batches.lock(in.batchId());
    if (!b.supplierCompanyId().equals(t.getPickupSupplierCompanyId())
        || !b.workspaceId().equals(stop.getWorkspaceId()))
      throw new BusinessRuleException(
          "Cargo must match the trip supplier and destination workspace.");
    operations.requireActiveCompany(b.supplierCompanyId());
    operations.requireActiveWorkspace(b.workspaceId());
    UUID owner = operations.workspaceOwner(b.workspaceId());
    operations.requireActiveCompany(owner);
    operations.requireShippingResponsibility(id, b.shippingResponsibility());
    if (b.shippingResponsibility().equals("SUPPLIER_ARRANGED")) {
      if (!t.getOrganizerCompanyId().equals(b.supplierCompanyId()))
        throw new BusinessRuleException(
            "Supplier-arranged cargo requires its supplier as organizer.");
      authz.require(authz.canCompany(t.getOrganizerCompanyId(), "COMPANY:supply_trip.manage"));
    } else {
      if (!t.getOrganizerCompanyId().equals(owner))
        throw new BusinessRuleException(
            "Buyer-pickup cargo requires the workspace owner as organizer.");
      authz.require(authz.canCompany(t.getOrganizerCompanyId(), "COMPANY:pickup_trip.manage"));
    }
    batches.allocate(b.id());
    var c =
        cargo.saveAndFlush(
            new TripCargo(
                id,
                t.getPickupSupplierCompanyId(),
                stop.getId(),
                b.id(),
                in.transportWeightKg(),
                operations.now()));
    record(t, "TRIP_CARGO_ADDED");
    return cargoView(c, batches.codes(List.of(c.getBatchId())).get(c.getBatchId()));
  }

  @Transactional
  public void removeCargo(UUID id, UUID cargoId) {
    var t = locks.lockReferences(id);
    authz.require(access.canManageTrip(id));
    state(t, "DRAFT");
    var c =
        cargo
            .findByIdAndTripId(cargoId, id)
            .orElseThrow(() -> new ResourceNotFoundException("Cargo was not found."));
    stops.lock(c.getStopId()).orElseThrow();
    batches.lock(c.getBatchId());
    if (c.getReleasedAt() != null) throw new ConflictException("Cargo already released.");
    c.release(operations.now());
    cargo.flush();
    batches.release(c.getBatchId());
    record(t, "TRIP_CARGO_RELEASED");
  }

  @Transactional
  public View lockManifest(UUID id) {
    var t = locks.lock(id);
    authz.require(access.canManageTrip(id));
    state(t, "DRAFT");
    var ss =
        stops.findByTripIdOrderBySequenceNumberAsc(id).stream()
            .filter(s -> s.getStatus().equals("PENDING"))
            .toList();
    var cc = cargo.findByTripIdAndReleasedAtIsNull(id);
    if (ss.isEmpty()
        || cc.isEmpty()
        || ss.stream().anyMatch(s -> cc.stream().noneMatch(c -> c.getStopId().equals(s.getId()))))
      throw new BusinessRuleException("Manifest requires cargo at every stop.");
    for (var s : ss) {
      stops.lock(s.getId()).orElseThrow();
      var location =
          catalog.requireLocation(
              s.getDestinationLocationId(), operations.workspaceOwner(s.getWorkspaceId()));
      s.snapshot(snapshot(location));
    }
    t.manifest(
        snapshot(catalog.requireLocation(t.getPickupLocationId(), t.getPickupSupplierCompanyId())));
    record(t, "TRIP_MANIFEST_LOCKED");
    trips.flush();
    return view(t, null);
  }

  @Transactional
  public void cancel(UUID id) {
    var t = locks.lockReferences(id);
    authz.require(access.canManageTrip(id));
    if (Set.of("IN_TRANSIT", "COMPLETED", "CANCELLED").contains(t.getStatus()))
      throw new BusinessRuleException("Trip cannot be cancelled after departure.");
    var ss = stops.findByTripIdOrderBySequenceNumberAsc(id);
    for (var s : ss) stops.lock(s.getId()).orElseThrow();
    var cc = cargo.findByTripIdAndReleasedAtIsNull(id);
    for (UUID batch : cc.stream().map(TripCargo::getBatchId).sorted().toList()) batches.lock(batch);
    Instant now = operations.now();
    for (var c : cc) {
      cargo.lock(c.getId()).orElseThrow();
      c.release(now);
      batches.release(c.getBatchId());
    }
    ss.forEach(TripStop::cancel);
    operations.closeAssignments(id, now);
    operations.cancelSelection(id, now, actors.current().userId());
    t.cancel();
    record(t, "TRIP_CANCELLED");
  }

  @Transactional(readOnly = true)
  public View get(UUID id, UUID workspace) {
    var t =
        trips.findById(id).orElseThrow(() -> new ResourceNotFoundException("Trip was not found."));
    return view(t, workspace);
  }

  private String snapshot(Location l) {
    var m = new LinkedHashMap<String, Object>();
    m.put("name", l.getName());
    m.put("address", l.getAddress());
    m.put("latitude", l.getLatitude());
    m.put("longitude", l.getLongitude());
    return json.writeValueAsString(m);
  }

  private View view(Trip t, UUID workspace) {
    var ss =
        stops.findByTripIdOrderBySequenceNumberAsc(t.getId()).stream()
            .filter(s -> t.getStatus().equals("CANCELLED") || !s.getStatus().equals("CANCELLED"))
            .filter(s -> workspace == null || s.getWorkspaceId().equals(workspace))
            .toList();
    var ids = ss.stream().map(TripStop::getId).collect(java.util.stream.Collectors.toSet());
    var cc =
        cargo.findByTripIdAndReleasedAtIsNull(t.getId()).stream()
            .filter(c -> ids.contains(c.getStopId()))
            .toList();
    var batchCodes = batches.codes(cc.stream().map(TripCargo::getBatchId).toList());
    return new View(
        t.getId(),
        t.getOrganizerCompanyId(),
        t.getPickupSupplierCompanyId(),
        t.getCarrierCompanyId(),
        t.getCode(),
        t.getSelectionMethod(),
        t.getStatus(),
        t.getBidDeadline(),
        json.readTree(t.getPickupSnapshot()),
        t.getStartedAt(),
        t.getCompletedAt(),
        ss.stream().map(this::stopView).toList(),
        cc.stream().map(c -> cargoView(c, batchCodes.get(c.getBatchId()))).toList());
  }

  private StopView stopView(TripStop s) {
    return new StopView(
        s.getId(),
        s.getSequenceNumber(),
        s.getWorkspaceId(),
        json.readTree(s.getDestinationSnapshot()),
        s.getStatus(),
        s.getArrivedAt(),
        s.getCompletedAt());
  }

  private CargoView cargoView(TripCargo c, String batchCode) {
    return new CargoView(
        c.getId(),
        c.getStopId(),
        c.getBatchId(),
        c.getTransportWeightKg(),
        c.getStatus(),
        batchCode);
  }

  private void state(Trip t, String s) {
    if (!t.getStatus().equals(s)) throw new ConflictException("Trip must be " + s + ".");
  }

  private void record(Trip t, String e) {
    audit.record(
        actors.current().userId(),
        authz.company().companyId(),
        null,
        e,
        "TRIP",
        t.getId(),
        Map.of());
    outbox.enqueue("TRIP", t.getId(), "domain.events", e, Map.of("tripId", t.getId()));
  }
}
