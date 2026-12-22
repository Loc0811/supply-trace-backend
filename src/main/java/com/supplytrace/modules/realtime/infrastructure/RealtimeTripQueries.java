package com.supplytrace.modules.realtime.infrastructure;

import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class RealtimeTripQueries {
  private final JdbcTemplate jdbc;

  public Set<UUID> pendingWorkspaces(UUID trip) {
    return new HashSet<>(
        jdbc.queryForList(
            "select distinct workspace_id from trip_stops where trip_id=? and status in"
                + " ('PENDING','ARRIVED')",
            UUID.class,
            trip));
  }

  public Map<String, Object> milestone(UUID trip, UUID sample) {
    var rows =
        jdbc.queryForList(
            "select area_name_snapshot,occurred_at from trip_events where trip_id=? and"
                + " source_event_id=? and event_type='PROVINCE_ENTERED'",
            trip,
            sample);
    if (rows.isEmpty()) return Map.of();
    var r = rows.getFirst();
    var result = new LinkedHashMap<String, Object>();
    result.put("areaName", r.get("area_name_snapshot"));
    result.put("occurredAt", ((java.sql.Timestamp) r.get("occurred_at")).toInstant().toString());
    return result;
  }
}
