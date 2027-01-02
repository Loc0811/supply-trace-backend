package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.Pageables;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TransportMarketRepository {
  private final ProvinceSearch provinceSearch;
  private final JdbcTemplate jdbc;
  private final NamedParameterJdbcTemplate named;

  public void requireVisible(UUID trip, UUID company) {
    if (!Boolean.TRUE.equals(
        jdbc.queryForObject(
            """
select exists(select 1 from trips t where t.id=? and (t.organizer_company_id=? or t.status in ('OPEN_FOR_BIDDING','BIDDING_CLOSED') or exists(select 1 from transport_invitations i where i.trip_id=t.id and i.transporter_company_id=?) or exists(select 1 from transport_bids b where b.trip_id=t.id and b.transporter_company_id=?) or exists(select 1 from transport_awards a where a.trip_id=t.id and a.transporter_company_id=?)))
""",
            Boolean.class,
            trip,
            company,
            company,
            company,
            company))) throw new ResourceNotFoundException("Transport opportunity was not found.");
  }

  public record MarketTrip(UUID id, String code, String pickupSnapshot, Instant bidDeadline) {}

  public record MarketStop(
      UUID tripId, UUID stopId, int sequenceNumber, String destinationSnapshot) {}

  public record MarketWeight(UUID tripId, BigDecimal weightKg) {}

  public List<MarketTrip> market(UUID company, String q, Pageable p) {
    p = Pageables.sanitize(p, Sort.unsorted());
    var args = new HashMap<String, Object>();
    String where = marketWhere(company, q, args);
    args.put("limit", p.getPageSize());
    args.put("offset", p.getOffset());
    return named.query(
        "select t.id,t.code,t.pickup_snapshot,t.bid_deadline from trips t"
            + where
            + " order by t.created_at desc,t.id desc limit :limit offset :offset",
        args,
        (r, n) ->
            new MarketTrip(
                r.getObject("id", UUID.class),
                r.getString("code"),
                r.getString("pickup_snapshot"),
                r.getTimestamp("bid_deadline").toInstant()));
  }

  public Map<UUID, MarketTrip> tripsByIds(Collection<UUID> ids) {
    if (ids.isEmpty()) return Map.of();
    var rows =
        named.query(
            "select id,code,pickup_snapshot,bid_deadline from trips where id in (:ids)",
            Map.of("ids", ids),
            (r, n) ->
                new MarketTrip(
                    r.getObject("id", UUID.class),
                    r.getString("code"),
                    r.getString("pickup_snapshot"),
                    r.getTimestamp("bid_deadline") == null
                        ? null
                        : r.getTimestamp("bid_deadline").toInstant()));
    Map<UUID, MarketTrip> result = new HashMap<>();
    rows.forEach(row -> result.put(row.id(), row));
    return result;
  }

  public List<MarketStop> stops(Collection<UUID> ids) {
    if (ids.isEmpty()) return List.of();
    return named.query(
        "select trip_id,id,sequence_number,destination_snapshot from trip_stops where trip_id in"
            + " (:ids) and status<>'CANCELLED' order by trip_id,sequence_number",
        Map.of("ids", ids),
        (r, n) ->
            new MarketStop(
                r.getObject("trip_id", UUID.class), r.getObject("id", UUID.class),
                r.getInt("sequence_number"), r.getString("destination_snapshot")));
  }

  public Map<UUID, BigDecimal> stopWeights(Collection<UUID> ids) {
    if (ids.isEmpty()) return Map.of();
    Map<UUID, BigDecimal> result = new HashMap<>();
    named.query(
        "select stop_id,case when count(*) filter(where transport_weight_kg is null)>0 then null"
            + " else sum(transport_weight_kg) end as weight_kg from trip_batches where trip_id in"
            + " (:ids) and released_at is null group by stop_id",
        Map.of("ids", ids),
        (org.springframework.jdbc.core.RowCallbackHandler)
            r -> result.put(r.getObject("stop_id", UUID.class), r.getBigDecimal("weight_kg")));
    return result;
  }

  public List<MarketWeight> weights(Collection<UUID> ids) {
    if (ids.isEmpty()) return List.of();
    return named.query(
        "select trip_id,case when count(*) filter(where transport_weight_kg is null)>0 then null"
            + " else sum(transport_weight_kg) end as weight_kg from trip_batches where trip_id in"
            + " (:ids) and released_at is null group by trip_id",
        Map.of("ids", ids),
        (r, n) ->
            new MarketWeight(r.getObject("trip_id", UUID.class), r.getBigDecimal("weight_kg")));
  }

  public long count(UUID company, String q) {
    var args = new HashMap<String, Object>();
    return named.queryForObject(
        "select count(*) from trips t" + marketWhere(company, q, args), args, Long.class);
  }

  public void expire(UUID trip, Instant now) {
    jdbc.update(
        "update transport_invitations set status='EXPIRED' where trip_id=? and status='PENDING' and"
            + " expires_at<=?",
        trip,
        java.sql.Timestamp.from(now));
  }

  public boolean pending(UUID trip) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from transport_invitations where trip_id=? and"
                + " status='PENDING')",
            Boolean.class,
            trip));
  }

  private String marketWhere(UUID company, String raw, Map<String, Object> args) {
    args.put("company", company);
    String where =
        " where t.status='OPEN_FOR_BIDDING' and t.organizer_company_id<>:company and"
            + " t.bid_deadline>clock_timestamp()";
    String q = Pageables.normalizeSearch(raw);
    if (Pageables.isUuid(q)) {
      args.put("searchId", UUID.fromString(q));
      return where + " and t.id=:searchId";
    }
    if (q == null) return where;
    args.put("pattern", "%" + Pageables.escapeLike(q) + "%");
    String pickupProvince = provinceSearch.predicate("t.pickup_snapshot", q, args, "pickupArea");
    String stopProvince = provinceSearch.predicate("s.destination_snapshot", q, args, "stopArea");
    return where
        + " and (t.code ilike :pattern escape '!'"
        + " or t.pickup_snapshot->>'name' ilike :pattern escape '!'"
        + " or t.pickup_snapshot->>'address' ilike :pattern escape '!' or "
        + pickupProvince
        + " or exists(select 1 from trip_stops s where s.trip_id=t.id and s.status<>'CANCELLED' and"
        + " (s.destination_snapshot->>'name' ilike :pattern escape '!' or"
        + " s.destination_snapshot->>'address' ilike :pattern escape '!' or "
        + stopProvince
        + ")))";
  }
}
