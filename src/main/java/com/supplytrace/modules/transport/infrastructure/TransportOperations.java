package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.shared.exception.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TransportOperations {
  private final JdbcTemplate jdbc;

  public boolean undelivered(UUID stop) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from trip_batches where stop_id=? and released_at is null and"
                + " status<>'DELIVERED')",
            Boolean.class,
            stop));
  }

  public boolean uncompletedStops(UUID trip) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from trip_stops where trip_id=? and status not in"
                + " ('COMPLETED','CANCELLED'))",
            Boolean.class,
            trip));
  }

  public Instant now() {
    return jdbc.queryForObject("select clock_timestamp()", OffsetDateTime.class).toInstant();
  }

  public Map<String, Object> meta(UUID trip) {
    var r =
        jdbc.queryForList(
            "select organizer_company_id,pickup_supplier_company_id,carrier_company_id,version from"
                + " trips where id=?",
            trip);
    if (r.isEmpty()) throw new ResourceNotFoundException("Trip was not found.");
    return r.getFirst();
  }

  public Set<UUID> workspaceIds(UUID trip) {
    return new HashSet<>(
        jdbc.queryForList(
            "select distinct workspace_id from trip_stops where trip_id=? and status<>'CANCELLED'",
            UUID.class,
            trip));
  }

  public Map<UUID, String> companyNames(Collection<UUID> ids) {
    if (ids.isEmpty()) return Map.of();
    var unique = new LinkedHashSet<>(ids);
    String placeholders = String.join(",", Collections.nCopies(unique.size(), "?"));
    Map<UUID, String> names = new HashMap<>();
    jdbc.query(
        "select id,name from companies where id in (" + placeholders + ")",
        (org.springframework.jdbc.core.RowCallbackHandler)
            row -> names.put(row.getObject("id", UUID.class), row.getString("name")),
        unique.toArray());
    return names;
  }

  public Set<UUID> orderIds(UUID trip) {
    return new HashSet<>(
        jdbc.queryForList(
            "select distinct b.order_id from trip_batches c join batches b on b.id=c.batch_id where"
                + " c.trip_id=? and c.released_at is null",
            UUID.class,
            trip));
  }

  public UUID workspaceOwner(UUID ws) {
    var r = jdbc.queryForList("select owner_company_id from workspaces where id=?", ws);
    if (r.isEmpty()) throw new ResourceNotFoundException("Workspace was not found.");
    return (UUID) r.getFirst().get("owner_company_id");
  }

  public void lockCompany(UUID c) {
    if (jdbc.queryForList("select id from companies where id=? for share", c).isEmpty())
      throw new ResourceNotFoundException("Trip participant company was not found.");
  }

  public void lockWorkspace(UUID ws, Set<UUID> companies) {
    var r = jdbc.queryForList("select owner_company_id from workspaces where id=? for share", ws);
    if (r.isEmpty()) throw new ResourceNotFoundException("Workspace was not found.");
    if (!companies.contains((UUID) r.getFirst().get("owner_company_id")))
      throw new ConflictException("Workspace ownership changed; retry.");
  }

  public void requireActiveCompany(UUID company) {
    if (!Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from companies where id=? and status='ACTIVE')",
            Boolean.class,
            company))) throw new BusinessRuleException("Company is inactive.");
  }

  public void requireActiveWorkspace(UUID workspace) {
    if (!Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from workspaces where id=? and status='ACTIVE')",
            Boolean.class,
            workspace))) throw new BusinessRuleException("Workspace is inactive.");
  }

  public void requireShippingResponsibility(UUID trip, String responsibility) {
    if (Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from trip_batches c join batches b on b.id=c.batch_id join"
                + " supply_orders o on o.id=b.order_id where c.trip_id=? and c.released_at is null"
                + " and o.shipping_responsibility<>?)",
            Boolean.class,
            trip,
            responsibility)))
      throw new BusinessRuleException("A trip cannot mix shipping responsibilities.");
  }

  public void bundle(UUID c, String code) {
    if (!Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from company_bundles cb join permission_bundles b on"
                + " b.id=cb.bundle_id where cb.company_id=? and cb.disabled_at is null and b.code=?"
                + " and b.status='ACTIVE')",
            Boolean.class,
            c,
            code))) throw new BusinessRuleException("Company must enable " + code + ".");
  }

  public BigDecimal totalWeight(UUID trip) {
    return jdbc.queryForObject(
        "select coalesce(sum(transport_weight_kg),0) from trip_batches where trip_id=? and"
            + " released_at is null",
        BigDecimal.class,
        trip);
  }

  public boolean missingWeight(UUID trip) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from trip_batches where trip_id=? and released_at is null and"
                + " transport_weight_kg is null)",
            Boolean.class,
            trip));
  }

  public UUID workspaceForReceipt(UUID batch) {
    var r =
        jdbc.queryForList(
            "select o.workspace_id from batches b join supply_orders o on o.id=b.order_id where"
                + " b.id=?",
            UUID.class,
            batch);
    if (r.isEmpty()) throw new ResourceNotFoundException("Batch was not found.");
    return r.getFirst();
  }

  public UUID tripForBatch(UUID batch) {
    var r =
        jdbc.queryForList(
            "select trip_id from trip_batches where batch_id=? and released_at is null",
            UUID.class,
            batch);
    if (r.isEmpty()) throw new BusinessRuleException("Batch has no live trip allocation.");
    return r.getFirst();
  }

  public void closeAssignments(UUID trip, Instant now) {
    jdbc.update(
        "update trip_assignments set ended_at=? where trip_id=? and ended_at is null",
        java.sql.Timestamp.from(now),
        trip);
  }

  public void cancelSelection(UUID trip, Instant now, UUID actor) {
    jdbc.update(
        "update transport_invitations set status='CANCELLED',responded_at=? where trip_id=? and"
            + " status='PENDING'",
        java.sql.Timestamp.from(now),
        trip);
    jdbc.update(
        "update transport_bids set status='NOT_SELECTED' where trip_id=? and status='SUBMITTED'",
        trip);
    jdbc.update(
        "update transport_awards set"
            + " status='REVOKED',revoked_at=?,revoked_by=?,revocation_reason='Trip cancelled' where"
            + " trip_id=? and status='ACTIVE'",
        java.sql.Timestamp.from(now),
        actor,
        trip);
  }
}
