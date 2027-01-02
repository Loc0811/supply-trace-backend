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

  public UUID invitedCarrier(UUID invitationId) {
    if (invitationId == null) return null;
    var rows =
        jdbc.queryForList(
            "select transporter_company_id from transport_invitations where id=?",
            UUID.class,
            invitationId);
    return rows.isEmpty() ? null : rows.getFirst();
  }

  public boolean activeUser(UUID user) {
    if (user == null) return false;
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from users where id=? and status='ACTIVE')",
            Boolean.class,
            user));
  }

  public Set<UUID> workspaceCompanyUsers(UUID workspace, UUID company, String code) {
    if (workspace == null || company == null) return Set.of();
    return new HashSet<>(
        jdbc.queryForList(
            """
            select distinct u.id from users u
            join company_memberships cm on cm.user_id=u.id and cm.status='ACTIVE' and cm.left_at is null
            join companies c on c.id=cm.company_id and c.status='ACTIVE'
            join workspace_companies wc on wc.company_id=c.id and wc.status='ACTIVE' and wc.left_at is null
            join workspaces w on w.id=wc.workspace_id and w.status='ACTIVE'
            join workspace_memberships wm on wm.workspace_company_id=wc.id and wm.company_membership_id=cm.id and wm.status='ACTIVE'
            join workspace_member_roles mr on mr.workspace_membership_id=wm.id and mr.workspace_company_id=wc.id
            join workspace_roles r on r.id=mr.role_id and r.workspace_company_id=wc.id and r.status='ACTIVE'
            join workspace_role_permissions rp on rp.role_id=r.id
            join workspace_company_permissions ceiling on ceiling.workspace_company_id=wc.id and ceiling.permission_code=rp.permission_code
            join permissions p on p.code=rp.permission_code and p.scope='WORKSPACE' and p.is_active
            where u.status='ACTIVE' and w.id=? and c.id=? and p.code=?
            and exists(select 1 from permission_bundle_permissions bp join company_bundles cb on cb.bundle_id=bp.bundle_id
              join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
              where bp.permission_code=p.code and cb.company_id=c.id and cb.disabled_at is null)
            """,
            UUID.class,
            workspace,
            company,
            code));
  }

  public Set<UUID> eligibleBidSuppliers(UUID workspace, UUID workspaceProductId) {
    if (workspace == null || workspaceProductId == null) return Set.of();
    return new HashSet<>(
        jdbc.queryForList(
            """
            select distinct u.id from users u
            join company_memberships cm on cm.user_id=u.id and cm.status='ACTIVE' and cm.left_at is null
            join companies c on c.id=cm.company_id and c.status='ACTIVE'
            join workspace_companies wc on wc.company_id=c.id and wc.status='ACTIVE' and wc.left_at is null
            join workspaces w on w.id=wc.workspace_id and w.status='ACTIVE'
            join workspace_memberships wm on wm.workspace_company_id=wc.id and wm.company_membership_id=cm.id and wm.status='ACTIVE'
            join workspace_member_roles mr on mr.workspace_membership_id=wm.id and mr.workspace_company_id=wc.id
            join workspace_roles r on r.id=mr.role_id and r.workspace_company_id=wc.id and r.status='ACTIVE'
            join workspace_role_permissions rp on rp.role_id=r.id
            join workspace_company_permissions ceiling on ceiling.workspace_company_id=wc.id and ceiling.permission_code=rp.permission_code
            join permissions p on p.code=rp.permission_code and p.scope='WORKSPACE' and p.is_active
            where u.status='ACTIVE' and w.id=? and p.code='WORKSPACE:order.respond'
            and exists(select 1 from permission_bundle_permissions bp join company_bundles cb on cb.bundle_id=bp.bundle_id
              join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
              where bp.permission_code=p.code and cb.company_id=c.id and cb.disabled_at is null)
            and exists(select 1 from product_mappings m join supplier_products sp on sp.id=m.supplier_product_id
              where m.workspace_id=w.id and m.workspace_product_id=? and m.status='APPROVED'
                and sp.company_id=c.id and sp.status='ACTIVE')
            """,
            UUID.class,
            workspace,
            workspaceProductId));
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
