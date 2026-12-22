package com.supplytrace.modules.procurement.infrastructure;

import com.supplytrace.shared.exception.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ProcurementOperationsRepository {
  private final JdbcTemplate jdbc;

  // PostgreSQL CURRENT_TIMESTAMP is frozen at transaction start; refresh after acquiring the order
  // lock.
  // https://www.postgresql.org/docs/16/functions-datetime.html#FUNCTIONS-DATETIME-CURRENT
  public Instant now() {
    return jdbc.queryForObject("select clock_timestamp()", java.time.OffsetDateTime.class)
        .toInstant();
  }

  public void lockCompany(UUID company) {
    if (jdbc.queryForList(
            "select id from companies where id=? and status='ACTIVE' for share", company)
        .isEmpty()) throw new BusinessRuleException("Company is inactive.");
  }

  public UUID activeWorkspace(UUID workspace) {
    var rows =
        jdbc.queryForList(
            "select owner_company_id from workspaces where id=? and status='ACTIVE' for share",
            workspace);
    if (rows.isEmpty()) throw new ResourceNotFoundException("Active workspace was not found.");
    return (UUID) rows.getFirst().get("owner_company_id");
  }

  public boolean pendingInvitation(UUID order) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from supply_invitations where order_id=? and status='PENDING')",
            Boolean.class,
            order));
  }

  public void expireInvitations(UUID order, Instant now) {
    jdbc.update(
        "update supply_invitations set status='EXPIRED' where order_id=? and status='PENDING' and"
            + " expires_at<=?",
        order,
        java.sql.Timestamp.from(now));
  }

  public void cancelSelections(UUID order) {
    jdbc.update(
        "update supply_invitations set status='CANCELLED',responded_at=clock_timestamp() where"
            + " order_id=? and status='PENDING'",
        order);
    jdbc.update(
        "update supply_bids set status='NOT_SELECTED' where order_id=?"
            + " and status in ('SUBMITTED','NOT_SELECTED')",
        order);
  }
}
