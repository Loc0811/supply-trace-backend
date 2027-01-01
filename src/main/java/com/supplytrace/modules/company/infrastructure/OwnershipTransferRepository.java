package com.supplytrace.modules.company.infrastructure;

import com.supplytrace.modules.company.api.OwnershipTransferDtos.View;
import com.supplytrace.shared.exception.*;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class OwnershipTransferRepository {
  private final JdbcTemplate jdbc;

  public record Company(UUID owner, String status) {}

  public record Request(UUID id, UUID from, UUID to, String status, Instant expiresAt) {}

  public Company lockCompany(UUID company) {
    return jdbc
        .query(
            "select owner_user_id,status from companies where id=? for update",
            (r, n) -> new Company(r.getObject(1, UUID.class), r.getString(2)),
            company)
        .stream()
        .findFirst()
        .orElseThrow(() -> new ResourceNotFoundException("Company was not found."));
  }

  public Instant now() {
    return jdbc.queryForObject("select clock_timestamp()", java.time.OffsetDateTime.class)
        .toInstant();
  }

  public List<View> list(UUID company) {
    return jdbc.query(
        """
        select t.id,t.company_id,t.from_user_id,f.full_name,t.to_user_id,u.full_name,
          case when t.status='PENDING' and t.expires_at<=clock_timestamp() then 'EXPIRED' else t.status end,
          t.created_at,t.expires_at,t.resolved_at
        from ownership_transfer_requests t join users f on f.id=t.from_user_id
        join users u on u.id=t.to_user_id where t.company_id=? order by t.created_at desc,t.id desc
        """,
        (r, n) ->
            new View(
                r.getObject(1, UUID.class),
                r.getObject(2, UUID.class),
                r.getObject(3, UUID.class),
                r.getString(4),
                r.getObject(5, UUID.class),
                r.getString(6),
                r.getString(7),
                r.getTimestamp(8).toInstant(),
                r.getTimestamp(9).toInstant(),
                r.getTimestamp(10) == null ? null : r.getTimestamp(10).toInstant()),
        company);
  }

  public void expire(UUID company, Instant now) {
    jdbc.update(
        "update ownership_transfer_requests set status='EXPIRED',resolved_at=? where company_id=?"
            + " and status='PENDING' and expires_at<=?",
        Timestamp.from(now),
        company,
        Timestamp.from(now));
  }

  public boolean pending(UUID company) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from ownership_transfer_requests where company_id=? and"
                + " status='PENDING')",
            Boolean.class,
            company));
  }

  // The caller holds the company lock, shared by membership suspension and leave.
  public UUID activeMember(UUID company, UUID user) {
    return jdbc
        .queryForList(
            """
            select m.id from company_memberships m join users u on u.id=m.user_id
            where m.company_id=? and m.user_id=? and m.status='ACTIVE' and m.left_at is null
              and u.status='ACTIVE' for update of m
            """,
            UUID.class,
            company,
            user)
        .stream()
        .findFirst()
        .orElseThrow(
            () ->
                new BusinessRuleException("Recipient must be an active employee in this company."));
  }

  public UUID create(UUID company, UUID from, UUID to, Instant now, Instant expires) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into"
            + " ownership_transfer_requests(id,company_id,from_user_id,to_user_id,created_at,expires_at)"
            + " values (?,?,?,?,?,?)",
        id,
        company,
        from,
        to,
        Timestamp.from(now),
        Timestamp.from(expires));
    return id;
  }

  public Request lock(UUID company, UUID id) {
    return jdbc
        .query(
            "select id,from_user_id,to_user_id,status,expires_at from ownership_transfer_requests"
                + " where company_id=? and id=? for update",
            (r, n) ->
                new Request(
                    r.getObject(1, UUID.class),
                    r.getObject(2, UUID.class),
                    r.getObject(3, UUID.class),
                    r.getString(4),
                    r.getTimestamp(5).toInstant()),
            company,
            id)
        .stream()
        .findFirst()
        .orElseThrow(() -> new ResourceNotFoundException("Ownership transfer was not found."));
  }

  public void resolve(UUID id, String status, Instant now) {
    jdbc.update(
        "update ownership_transfer_requests set status=?,resolved_at=? where id=?",
        status,
        Timestamp.from(now),
        id);
  }

  public void transfer(UUID company, UUID from, UUID to, UUID member, UUID actor) {
    var roles =
        jdbc.queryForList(
            "select id from company_roles where company_id=? and is_system_default=true and"
                + " status='ACTIVE'",
            UUID.class,
            company);
    if (roles.isEmpty()) throw new BusinessRuleException("Company owner role is unavailable.");
    jdbc.update(
        "update companies set owner_user_id=?,updated_at=clock_timestamp(),version=version+1 where"
            + " id=?",
        to,
        company);
    for (UUID role : roles) {
      jdbc.update(
          "insert into company_member_roles(company_id,membership_id,role_id,assigned_by) values"
              + " (?,?,?,?) on conflict do nothing",
          company,
          member,
          role,
          actor);
    }
    jdbc.update(
        """
        delete from company_member_roles mr using company_roles r,company_memberships m
        where mr.role_id=r.id and mr.membership_id=m.id and mr.company_id=? and r.company_id=?
          and r.is_system_default=true and m.user_id=?
        """,
        company,
        company,
        from);
  }
}
