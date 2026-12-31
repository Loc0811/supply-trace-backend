package com.supplytrace.modules.realtime.infrastructure;

import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class NotificationQueries {
  private final JdbcTemplate jdbc;

  public Map<String, Object> trip(UUID id) {
    var rows =
        jdbc.queryForList(
            "select id,organizer_company_id,pickup_supplier_company_id,carrier_company_id from"
                + " trips where id=?",
            id);
    return rows.isEmpty() ? Map.of() : rows.getFirst();
  }

  public Set<UUID> workspaces(UUID trip) {
    return new HashSet<>(
        jdbc.queryForList(
            "select distinct workspace_id from trip_stops where trip_id=? and status<>'CANCELLED'",
            UUID.class,
            trip));
  }

  public Set<UUID> driver(UUID trip) {
    return new HashSet<>(
        jdbc.queryForList(
            "select m.user_id from trip_assignments a join company_memberships m on"
                + " m.id=a.driver_membership_id and m.status='ACTIVE' and m.left_at is null join"
                + " users u on u.id=m.user_id and u.status='ACTIVE' where a.trip_id=? and"
                + " a.ended_at is null",
            UUID.class,
            trip));
  }

  public UUID requestedBy(UUID job) {
    var rows =
        jdbc.queryForList(
            "select j.requested_by from document_extraction_jobs j join users u on"
                + " u.id=j.requested_by and u.status='ACTIVE' where j.id=?",
            UUID.class,
            job);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public UUID awardedCarrier(UUID award) {
    if (award == null) return null;
    var rows =
        jdbc.queryForList(
            "select transporter_company_id from transport_awards where id=?", UUID.class, award);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public boolean insert(
      UUID id,
      UUID user,
      UUID source,
      String type,
      String title,
      String targetType,
      UUID target,
      Instant now) {
    return jdbc.update(
            "insert into"
                + " notifications(id,user_id,source_event_id,type,title,body,target_type,target_id,created_at)"
                + " values (?,?,?,?,?,'Thông tin nghiệp vụ đã được cập nhật. Mở bản ghi để xem theo"
                + " quyền hiện tại.',?,?,?) on conflict(user_id,source_event_id,type) do nothing",
            id,
            user,
            source,
            type,
            title,
            targetType,
            target,
            java.sql.Timestamp.from(now))
        > 0;
  }

  public List<UUID> affectedCompanyUsers(UUID company) {
    return jdbc.queryForList(
        "select user_id from company_memberships where company_id=? and left_at is null",
        UUID.class,
        company);
  }

  public boolean activeMember(UUID company, UUID user) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from company_memberships m join users u on u.id=m.user_id and"
                + " u.status='ACTIVE' where m.company_id=? and m.user_id=? and m.status='ACTIVE'"
                + " and m.left_at is null)",
            Boolean.class,
            company,
            user));
  }

  public UUID companyMemberUser(UUID member) {
    return jdbc
        .queryForList("select user_id from company_memberships where id=?", UUID.class, member)
        .stream()
        .findFirst()
        .orElse(null);
  }

  public List<UUID> affectedWorkspaceUsers(UUID participation) {
    return jdbc.queryForList(
        "select cm.user_id from workspace_memberships wm join company_memberships cm on"
            + " cm.id=wm.company_membership_id where wm.workspace_company_id=?",
        UUID.class,
        participation);
  }

  public UUID workspaceMemberUser(UUID member) {
    return jdbc
        .queryForList(
            "select cm.user_id from workspace_memberships wm join company_memberships cm on"
                + " cm.id=wm.company_membership_id where wm.id=?",
            UUID.class,
            member)
        .stream()
        .findFirst()
        .orElse(null);
  }
}
