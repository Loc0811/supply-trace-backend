package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.api.TripDtos.EventView;
import com.supplytrace.modules.transport.api.TripDtos.Summary;
import com.supplytrace.shared.web.PageResponse;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TripReadRepository {
  private final NamedParameterJdbcTemplate jdbc;
  private static final String SUMMARY_COLUMNS =
      "t.id,t.organizer_company_id,t.pickup_supplier_company_id,t.carrier_company_id,t.code,t.selection_method,t.status,t.bid_deadline,t.created_at,t.started_at,t.completed_at";
  private static final String PARTICIPANT =
      """
      ((:organizer and t.organizer_company_id=:company)
      or (:carrier and t.carrier_company_id=:company)
      or (:driver and exists(select 1 from trip_assignments a where a.trip_id=t.id
        and a.driver_membership_id=:member and (a.ended_at is null
        or (t.status='COMPLETED' and a.ended_at=t.completed_at)))))
      """;
  private static final RowMapper<Summary> SUMMARY =
      (r, n) ->
          new Summary(
              r.getObject("id", UUID.class),
              r.getObject("organizer_company_id", UUID.class),
              r.getObject("pickup_supplier_company_id", UUID.class),
              r.getObject("carrier_company_id", UUID.class),
              r.getString("code"),
              r.getString("selection_method"),
              r.getString("status"),
              instant(r, "bid_deadline"),
              instant(r, "created_at"),
              instant(r, "started_at"),
              instant(r, "completed_at"));

  public PageResponse<Summary> participants(
      UUID company,
      UUID member,
      boolean organizer,
      boolean carrier,
      boolean driver,
      Pageable page) {
    var args =
        new HashMap<String, Object>(
            Map.of(
                "company",
                company,
                "member",
                member,
                "organizer",
                organizer,
                "carrier",
                carrier,
                "driver",
                driver));
    return summaries(PARTICIPANT, args, page);
  }

  public PageResponse<Summary> workspace(UUID workspace, Pageable page) {
    return summaries(
        "exists(select 1 from trip_stops s where s.trip_id=t.id and s.workspace_id=:workspace and"
            + " s.status<>'CANCELLED')",
        new HashMap<>(Map.of("workspace", workspace)),
        page);
  }

  private PageResponse<Summary> summaries(String where, Map<String, Object> args, Pageable page) {
    long total =
        jdbc.queryForObject("select count(*) from trips t where " + where, args, Long.class);
    args.put("limit", page.getPageSize());
    args.put("offset", page.getOffset());
    var rows =
        jdbc.query(
            "select "
                + SUMMARY_COLUMNS
                + " from trips t where "
                + where
                + " order by t.created_at desc,t.id limit :limit offset :offset",
            args,
            SUMMARY);
    return page(rows, total, page);
  }

  public PageResponse<EventView> events(UUID trip, UUID workspace, Pageable page) {
    var args = new HashMap<String, Object>();
    args.put("trip", trip);
    String where = "e.trip_id=:trip ";
    if (workspace != null) {
      args.put("workspace", workspace);
      where +=
          """
          and (e.event_type<>'STOP_ARRIVED' or exists(select 1 from trip_stops s
            where s.id=e.stop_id and s.trip_id=e.trip_id and s.workspace_id=:workspace))
          and (exists(select 1 from trip_stops s where s.trip_id=e.trip_id and s.workspace_id=:workspace and s.status in ('PENDING','ARRIVED'))
            or e.occurred_at<=(select max(s.completed_at) from trip_stops s where s.trip_id=e.trip_id and s.workspace_id=:workspace))
          """;
    }
    long total =
        jdbc.queryForObject("select count(*) from trip_events e where " + where, args, Long.class);
    args.put("limit", page.getPageSize());
    args.put("offset", page.getOffset());
    var rows =
        jdbc.query(
            "select e.* from trip_events e where "
                + where
                + " order by e.occurred_at,e.recorded_at,e.id limit :limit offset :offset",
            args,
            (r, n) ->
                new EventView(
                    r.getObject("id", UUID.class),
                    r.getObject("trip_id", UUID.class),
                    r.getString("event_type"),
                    r.getObject("stop_id", UUID.class),
                    r.getObject("area_id", UUID.class),
                    r.getString("area_name_snapshot"),
                    r.getBigDecimal("latitude"),
                    r.getBigDecimal("longitude"),
                    instant(r, "occurred_at"),
                    instant(r, "recorded_at"),
                    r.getObject("source_event_id", UUID.class),
                    r.getObject("actor_user_id", UUID.class),
                    r.getString("description")));
    return page(rows, total, page);
  }

  private static Instant instant(ResultSet r, String field) throws SQLException {
    var value = r.getTimestamp(field);
    return value == null ? null : value.toInstant();
  }

  private static <T> PageResponse<T> page(List<T> rows, long total, Pageable p) {
    return new PageResponse<>(
        rows,
        p.getPageNumber(),
        p.getPageSize(),
        total,
        (int) ((total + p.getPageSize() - 1) / p.getPageSize()));
  }
}
