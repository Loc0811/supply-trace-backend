package com.supplytrace.modules.transport.application;

import com.supplytrace.geo.ProvinceIndex;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class TripEventService {
  private final JdbcTemplate jdbc;
  private final ProvinceIndex provinces;

  @Transactional(propagation = Propagation.MANDATORY)
  public boolean record(
      UUID trip,
      String type,
      BigDecimal latitude,
      BigDecimal longitude,
      Instant occurred,
      UUID source,
      UUID actor,
      String description) {
    return record(trip, type, latitude, longitude, occurred, source, actor, description, null);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public boolean record(
      UUID trip,
      String type,
      BigDecimal latitude,
      BigDecimal longitude,
      Instant occurred,
      UUID source,
      UUID actor,
      String description,
      UUID stop) {
    var area =
        latitude == null
            ? Optional.<ProvinceIndex.Province>empty()
            : provinces.lookup(latitude.doubleValue(), longitude.doubleValue());
    UUID areaId =
        area.map(
                a ->
                    jdbc
                        .queryForList(
                            "select id from administrative_areas where code=? and"
                                + " boundary_version=? and is_active",
                            UUID.class,
                            a.code(),
                            a.boundaryVersion())
                        .stream()
                        .findFirst()
                        .orElse(null))
            .orElse(null);
    return jdbc.update(
"""
insert into trip_events(id,trip_id,event_type,area_id,area_name_snapshot,latitude,longitude,occurred_at,source_event_id,actor_user_id,description,stop_id) values (?,?,?,?,?,?,?,?,?,?,?,?) on conflict (trip_id,source_event_id,event_type) where source_event_id is not null do nothing
""",
            UUID.randomUUID(),
            trip,
            type,
            areaId,
            area.map(ProvinceIndex.Province::name).orElse(null),
            latitude,
            longitude,
            java.sql.Timestamp.from(occurred),
            source,
            actor,
            description,
            stop)
        > 0;
  }
}
