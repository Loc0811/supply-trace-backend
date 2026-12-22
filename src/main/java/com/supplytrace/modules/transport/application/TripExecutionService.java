package com.supplytrace.modules.transport.application;

import com.supplytrace.modules.access.application.*;
import com.supplytrace.modules.batch.application.BatchTransportService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.transport.api.GpsDtos.*;
import com.supplytrace.modules.transport.api.TripDtos.Start;
import com.supplytrace.modules.transport.domain.*;
import com.supplytrace.modules.transport.infrastructure.*;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class TripExecutionService {
  private final TripLockService locks;
  private final TripStopRepository stops;
  private final TripCargoRepository cargo;
  private final BatchTransportService batches;
  private final TripDispatchService dispatch;
  private final DispatchRepository driver;
  private final TransportOperations operations;
  private final TripAccessEvaluator access;
  private final AuthorizationService authz;
  private final CurrentActorProvider actors;
  private final TripEventService events;
  private final AuditLogService audit;
  private final OutboxService outbox;
  private final KafkaTemplate<String, String> kafka;
  private final ObjectMapper json;

  @Transactional
  public void start(UUID id, Start in) {
    var t = locks.lock(id);
    authz.require(access.canStartTrip(id));
    if ((in.latitude() == null) != (in.longitude() == null))
      throw new BusinessRuleException("Starting coordinates must be a pair.");
    var ss = stops.findByTripIdOrderBySequenceNumberAsc(id);
    for (var s : ss) stops.lock(s.getId()).orElseThrow();
    var cc = cargo.findByTripIdAndReleasedAtIsNull(id);
    if (cc.isEmpty()) throw new BusinessRuleException("Trip has no cargo.");
    for (UUID b : cc.stream().map(TripCargo::getBatchId).sorted().toList()) batches.lock(b);
    for (var c : cc) cargo.lock(c.getId()).orElseThrow();
    dispatch.validateCurrent(t);
    Instant now = operations.now();
    for (var c : cc) {
      c.load(now);
      batches.load(c.getBatchId());
    }
    t.start(now);
    events.record(
        id,
        "DEPARTED",
        in.latitude(),
        in.longitude(),
        now,
        null,
        actors.current().userId(),
        "Driver confirmed pickup and departure.");
    record(t, "TRIP_STARTED");
  }

  @Transactional
  public void arrive(UUID id, UUID stop) {
    var t = locks.lock(id);
    authz.require(access.canDriveTrip(id));
    var s =
        stops
            .lock(stop)
            .filter(x -> x.getTripId().equals(id))
            .orElseThrow(() -> new ResourceNotFoundException("Stop was not found in this trip."));
    if (s.getStatus().equals("ARRIVED")) return;
    if (!s.getStatus().equals("PENDING")) throw new ConflictException("Stop is already closed.");
    Instant now = operations.now();
    s.arrive(now);
    events.record(
        id,
        "STOP_ARRIVED",
        null,
        null,
        now,
        null,
        actors.current().userId(),
        "Arrived at stop " + stop,
        stop);
    record(t, "TRIP_STOP_ARRIVED", Map.of("stopId", stop, "workspaceId", s.getWorkspaceId()));
  }

  public Accepted gps(UUID id, List<Sample> samples) {
    if (samples == null || samples.isEmpty() || samples.size() > 50)
      throw new BusinessRuleException("Send 1..50 GPS samples.");
    authz.require(access.canDriveTrip(id));
    Instant now = operations.now();
    Set<UUID> unique = new HashSet<>();
    for (var s : samples) {
      if (s == null
          || s.sampleId() == null
          || s.latitude() == null
          || s.longitude() == null
          || s.accuracyMeters() == null
          || s.occurredAt() == null
          || s.latitude().abs().doubleValue() > 90
          || s.longitude().abs().doubleValue() > 180
          || s.accuracyMeters().signum() < 0
          || s.occurredAt().isAfter(now.plusSeconds(300))
          || !unique.add(s.sampleId()))
        throw new BusinessRuleException("Invalid, duplicate or future GPS sample.");
    }
    var a = driver.current(id);
    if (!a.get("driver_membership_id").equals(authz.company().membershipId()))
      throw new org.springframework.security.access.AccessDeniedException(
          "Driver assignment changed.");
    String payload =
        json.writeValueAsString(
            new Envelope(id, (UUID) a.get("id"), authz.company().membershipId(), now, samples));
    try {
      kafka.send("gps.telemetry", id.toString(), payload).get(5, TimeUnit.SECONDS);
    } catch (Exception ex) {
      if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
      throw new DomainException(
          HttpStatus.SERVICE_UNAVAILABLE,
          "GPS broker did not acknowledge this batch; retry with the same sample IDs.");
    }
    return new Accepted(id, samples.size());
  }

  private void record(Trip t, String e) {
    record(t, e, Map.of());
  }

  private void record(Trip t, String e, Map<String, ?> extra) {
    audit.record(
        actors.current().userId(),
        authz.company().companyId(),
        null,
        e,
        "TRIP",
        t.getId(),
        Map.of());
    var data = new HashMap<String, Object>();
    data.put("tripId", t.getId());
    data.putAll(extra);
    outbox.enqueue("TRIP", t.getId(), "domain.events", e, data);
  }
}
