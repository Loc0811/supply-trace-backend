package com.supplytrace.modules.transport.infrastructure;

import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class GpsStateRepository {
  private final JdbcTemplate jdbc;

  private String consumer(UUID trip) {
    return "gps-telemetry-worker:" + trip;
  }

  public boolean seen(UUID trip, UUID sample) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from processed_events where consumer_name=? and event_id=?)",
            Boolean.class,
            consumer(trip),
            sample));
  }

  public void mark(UUID trip, UUID sample) {
    jdbc.update(
        "insert into processed_events(consumer_name,event_id) values (?,?) on conflict do nothing",
        consumer(trip),
        sample);
  }

  public Map<String, Object> lastProvince(UUID trip) {
    var r =
        jdbc.queryForList(
            "select a.code,e.occurred_at,e.latitude,e.longitude,a.name from trip_events e join"
                + " administrative_areas a on a.id=e.area_id where e.trip_id=? and"
                + " e.event_type='PROVINCE_ENTERED' order by e.occurred_at desc,e.recorded_at desc"
                + " limit 1",
            trip);
    return r.isEmpty() ? Map.of() : r.getFirst();
  }

  public Optional<GpsCache.AreaState> state(UUID trip) {
    var rows =
        jdbc.queryForList(
            "select confirmed_area_code,candidate_area_code,candidate_count,last_occurred_at_millis"
                + " from trip_telemetry_state where trip_id=?",
            trip);
    if (rows.isEmpty()) return Optional.empty();
    var r = rows.getFirst();
    return Optional.of(
        new GpsCache.AreaState(
            (String) r.get("confirmed_area_code"),
            (String) r.get("candidate_area_code"),
            ((Number) r.get("candidate_count")).intValue(),
            ((Number) r.get("last_occurred_at_millis")).longValue()));
  }

  public void state(UUID trip, GpsCache.AreaState state) {
    jdbc.update(
"""
insert into trip_telemetry_state(trip_id,confirmed_area_code,candidate_area_code,candidate_count,last_occurred_at_millis) values (?,?,?,?,?)
on conflict(trip_id) do update set confirmed_area_code=excluded.confirmed_area_code,candidate_area_code=excluded.candidate_area_code,candidate_count=excluded.candidate_count,last_occurred_at_millis=excluded.last_occurred_at_millis,updated_at=clock_timestamp()
""",
        trip,
        state.confirmedAreaCode(),
        state.candidateAreaCode(),
        state.candidateCount(),
        state.lastOccurredAtMillis());
  }

  public boolean acceptedAssignment(UUID trip, UUID assignment, UUID driver, Instant acceptedAt) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from trip_assignments where id=? and trip_id=? and"
                + " driver_membership_id=? and assigned_at<=? and (ended_at is null or"
                + " ended_at>=?))",
            Boolean.class,
            assignment,
            trip,
            driver,
            java.sql.Timestamp.from(acceptedAt),
            java.sql.Timestamp.from(acceptedAt)));
  }
}
