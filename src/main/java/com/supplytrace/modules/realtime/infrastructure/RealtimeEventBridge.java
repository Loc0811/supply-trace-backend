package com.supplytrace.modules.realtime.infrastructure;

import com.supplytrace.modules.realtime.application.RealtimePublisher;
import com.supplytrace.modules.transport.application.TripLocationUpdated;
import com.supplytrace.shared.events.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class RealtimeEventBridge {
  private final RealtimePublisher publisher;
  private final RealtimeTripQueries queries;
  private final ProcessedEventStore processed;
  private static final Set<String> TYPES =
      Set.of(
          "TRIP_STARTED",
          "TRIP_PROVINCE_ENTERED",
          "TRIP_STOP_ARRIVED",
          "TRIP_STOP_COMPLETED",
          "TRIP_COMPLETED",
          "GOODS_RECEIVED",
          "TRANSPORT_AWARDED",
          "TRANSPORT_AWARD_REVOKED");

  /** GPS publishes this typed event only after its DB transaction commits. */
  @EventListener
  public void gps(TripLocationUpdated event) {
    trip(event.tripId(), "TRIP_LOCATION_UPDATED", event, null);
  }

  @Transactional
  public void handle(DomainEvent e) {
    if (!TYPES.contains(e.type()) || !processed.claim("realtime-event-bridge", e.id())) return;
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCommit() {
            try {
              dispatch(e);
            } catch (RuntimeException ex) {
              log.warn(
                  "Realtime delivery failed for event {}; clients can REST-resync.", e.id(), ex);
            }
          }
        });
  }

  private void dispatch(DomainEvent e) {
    UUID trip = e.type().equals("GOODS_RECEIVED") ? e.uuid("tripId") : e.aggregateId();
    if (trip == null) return;
    UUID workspace = e.uuid("workspaceId");
    var data = new LinkedHashMap<String, Object>();
    for (String key :
        List.of(
            "tripId", "workspaceId", "stopId", "batchId", "receiptId", "areaCode", "sampleId")) {
      var value = e.data().get(key);
      if (value != null && !value.isNull())
        data.put(key, value.isString() ? value.asString() : value.asText());
    }
    if (e.type().equals("TRIP_PROVINCE_ENTERED"))
      data.putAll(queries.milestone(trip, e.uuid("sampleId")));
    if (e.type().equals("TRIP_STOP_COMPLETED")
        && workspace != null
        && !queries.pendingWorkspaces(trip).contains(workspace)) {
      publisher.publishToTopic(
          "/topic/trips/" + trip + "/workspace/" + workspace,
          Map.of("type", "STOP_TRACKING_ENDED", "tripId", trip, "data", data));
      publisher.publishToTopic(
          "/topic/trips/" + trip + "/ops", Map.of("type", e.type(), "tripId", trip, "data", data));
      return;
    }
    trip(trip, e.type(), data, workspace);
  }

  private void trip(UUID trip, String type, Object data, UUID workspaceOnly) {
    var payload = Map.of("type", type, "tripId", trip, "data", data);
    publisher.publishToTopic("/topic/trips/" + trip + "/ops", payload);
    for (UUID workspace : queries.pendingWorkspaces(trip))
      if (workspaceOnly == null || workspaceOnly.equals(workspace))
        publisher.publishToTopic("/topic/trips/" + trip + "/workspace/" + workspace, payload);
  }
}
