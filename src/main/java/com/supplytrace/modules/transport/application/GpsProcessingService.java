package com.supplytrace.modules.transport.application;

import com.supplytrace.geo.ProvinceIndex;
import com.supplytrace.modules.transport.api.GpsDtos.*;
import com.supplytrace.modules.transport.infrastructure.*;
import com.supplytrace.shared.exception.BusinessRuleException;
import com.supplytrace.shared.outbox.OutboxService;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import tools.jackson.databind.ObjectMapper;

@Service
@Slf4j
@RequiredArgsConstructor
public class GpsProcessingService {
  private final TripRepository trips;
  private final TransportOperations operations;
  private final GpsStateRepository samples;
  private final GpsCache cache;
  private final ProvinceIndex provinces;
  private final TripEventService events;
  private final OutboxService outbox;
  private final ObjectMapper json;
  private final ApplicationEventPublisher publisher;

  /** Trip-only worker lock: never acquire upstream Company/Order locks from this path. */
  @Transactional
  public void process(Envelope envelope, Sample point) {
    var trip = trips.lock(envelope.tripId());
    if (trip.isEmpty()) {
      invalid("UNKNOWN_TRIP", envelope.tripId().toString());
      return;
    }
    var t = trip.get();
    if (!t.getStatus().equals("IN_TRANSIT")
        || !samples.acceptedAssignment(
            t.getId(),
            envelope.assignmentId(),
            envelope.driverMembershipId(),
            envelope.acceptedAt())
        || point.accuracyMeters().doubleValue() > 1000) return;
    if (samples.seen(t.getId(), point.sampleId())) return;
    var last = samples.lastProvince(t.getId());
    String confirmed = (String) last.get("code");
    var old = samples.state(t.getId()).orElseGet(() -> cache.state(t.getId()));
    long lastEvent =
        last.isEmpty()
            ? Long.MIN_VALUE
            : ((java.sql.Timestamp) last.get("occurred_at")).toInstant().toEpochMilli();
    // The durable state also retains provinces whose area catalog row is inactive/missing.
    if (old.confirmedAreaCode() != null) confirmed = old.confirmedAreaCode();
    if (!Objects.equals(confirmed, old.confirmedAreaCode()))
      old =
          new GpsCache.AreaState(
              confirmed, null, 0, Math.max(old.lastOccurredAtMillis(), lastEvent));
    long time = point.occurredAt().toEpochMilli();
    String candidate = old.candidateAreaCode();
    int count = old.candidateCount();
    String nextConfirmed = confirmed;
    boolean latest = time >= old.lastOccurredAtMillis(), changed = false;
    var province =
        provinces.lookup(point.latitude().doubleValue(), point.longitude().doubleValue());
    if (latest && province.isPresent()) {
      String code = province.get().code();
      if (confirmed == null) {
        nextConfirmed = code;
        changed = true;
        candidate = null;
        count = 0;
      } else if (code.equals(confirmed)) {
        candidate = null;
        count = 0;
      } else {
        count = code.equals(candidate) ? count + 1 : 1;
        candidate = code;
        if (count >= 2) {
          nextConfirmed = code;
          changed = true;
          candidate = null;
          count = 0;
        }
      }
    }
    if (latest && province.isEmpty()) {
      candidate = null;
      count = 0;
    }
    if (changed
        && events.record(
            t.getId(),
            "PROVINCE_ENTERED",
            point.latitude(),
            point.longitude(),
            point.occurredAt(),
            point.sampleId(),
            null,
            "GPS confirmed province boundary crossing."))
      outbox.enqueue(
          "TRIP",
          t.getId(),
          "domain.events",
          "TRIP_PROVINCE_ENTERED",
          Map.of("tripId", t.getId(), "sampleId", point.sampleId(), "areaCode", nextConfirmed));
    samples.mark(t.getId(), point.sampleId());
    var state =
        new GpsCache.AreaState(
            nextConfirmed, candidate, count, Math.max(time, old.lastOccurredAtMillis()));
    samples.state(t.getId(), state);
    String latestJson = null;
    if (latest) {
      var p = new LinkedHashMap<String, Object>();
      p.put("tripId", t.getId());
      p.put("sampleId", point.sampleId());
      p.put("latitude", point.latitude());
      p.put("longitude", point.longitude());
      p.put("accuracyMeters", point.accuracyMeters());
      p.put("occurredAt", point.occurredAt().toString());
      p.put("occurredAtEpochMillis", time);
      p.put("areaCode", province.map(ProvinceIndex.Province::code).orElse(null));
      latestJson = json.writeValueAsString(p);
    }
    String position = latestJson;
    UUID id = t.getId();
    var update =
        latest
            ? new TripLocationUpdated(
                id,
                point.sampleId(),
                point.latitude(),
                point.longitude(),
                point.accuracyMeters(),
                point.occurredAt(),
                province.map(ProvinceIndex.Province::code).orElse(null))
            : null;
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            cache.committed(id, state, position);
            if (update != null)
              try {
                publisher.publishEvent(update);
              } catch (RuntimeException ex) {
                log.warn(
                    "Realtime GPS delivery failed for trip {}; the next position can refresh"
                        + " clients.",
                    id,
                    ex);
              }
          }
        });
  }

  @Transactional
  public void invalid(String code, String fingerprint) {
    outbox.enqueue(
        "GPS_RECORD",
        UUID.randomUUID(),
        "gps.telemetry.dlt",
        "GPS_TELEMETRY_REJECTED",
        Map.of("errorCode", code, "fingerprint", fingerprint));
  }

  public void validate(Envelope e) {
    if (e == null
        || e.tripId() == null
        || e.assignmentId() == null
        || e.driverMembershipId() == null
        || e.acceptedAt() == null
        || e.samples() == null
        || e.samples().isEmpty()
        || e.samples().size() > 50) throw new BusinessRuleException("Malformed GPS envelope.");
    Instant future = operations.now().plusSeconds(300);
    Set<UUID> ids = new HashSet<>();
    for (var s : e.samples())
      if (s == null
          || s.sampleId() == null
          || s.latitude() == null
          || s.longitude() == null
          || s.accuracyMeters() == null
          || s.occurredAt() == null
          || s.latitude().abs().doubleValue() > 90
          || s.longitude().abs().doubleValue() > 180
          || s.accuracyMeters().signum() < 0
          || s.occurredAt().isAfter(future)
          || !ids.add(s.sampleId())) throw new BusinessRuleException("Malformed GPS sample.");
  }
}
