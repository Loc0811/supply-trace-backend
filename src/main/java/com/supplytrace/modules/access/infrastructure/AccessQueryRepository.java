package com.supplytrace.modules.access.infrastructure;

import com.supplytrace.modules.access.domain.CompanyActor;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** All live cross-module authorization reads are concentrated here. No cached RBAC. */
@Repository
@RequiredArgsConstructor
public class AccessQueryRepository {
  private final JdbcTemplate jdbc;

  public boolean system(UUID user, String code) {
    return yes(
        """
        select exists(select 1 from users u join user_system_roles ur on ur.user_id=u.id
        join system_roles r on r.id=ur.role_id and r.status='ACTIVE'
        join system_role_permissions rp on rp.role_id=r.id
        join permissions p on p.code=rp.permission_code and p.scope='SYSTEM' and p.is_active
        where u.id=? and u.status='ACTIVE' and p.code=?)
        """,
        user,
        code);
  }

  public boolean company(UUID user, UUID company, String code) {
    return yes(
        """
        select exists(select 1 from users u
        join company_memberships m on m.user_id=u.id and m.status='ACTIVE' and m.left_at is null
        join companies c on c.id=m.company_id and c.status='ACTIVE'
        join permissions p on p.code=? and p.scope='COMPANY' and p.is_active
        where u.id=? and u.status='ACTIVE' and c.id=?
        and (not exists(select 1 from permission_bundle_permissions bp where bp.permission_code=p.code)
          or exists(select 1 from permission_bundle_permissions bp join company_bundles cb on cb.bundle_id=bp.bundle_id
            join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
            where bp.permission_code=p.code and cb.company_id=c.id and cb.disabled_at is null))
        and (c.owner_user_id=u.id or exists(select 1 from company_member_roles mr
          join company_roles r on r.id=mr.role_id and r.company_id=c.id and r.status='ACTIVE'
          join company_role_permissions rp on rp.role_id=r.id and rp.permission_code=p.code
          where mr.membership_id=m.id and mr.company_id=c.id)))
        """,
        code,
        user,
        company);
  }

  public boolean workspace(UUID user, UUID workspace, String code) {
    return yes(
        """
        select exists(select 1 from users u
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
        where u.id=? and u.status='ACTIVE' and w.id=? and p.code=?
        and (p.code<>'WORKSPACE:settings.manage' or c.id=w.owner_company_id)
        and exists(select 1 from permission_bundle_permissions bp join company_bundles cb on cb.bundle_id=bp.bundle_id
          join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
          where bp.permission_code=p.code and cb.company_id=c.id and cb.disabled_at is null))
        """,
        user,
        workspace,
        code);
  }

  public boolean workspaceOwner(UUID user, UUID workspace, String code) {
    return yes(
        """
        select exists(select 1 from users u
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
        where u.id=? and u.status='ACTIVE' and w.id=? and p.code=? and c.id=w.owner_company_id
        and exists(select 1 from permission_bundle_permissions bp join company_bundles cb on cb.bundle_id=bp.bundle_id
          join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
          where bp.permission_code=p.code and cb.company_id=c.id and cb.disabled_at is null))
        """,
        user,
        workspace,
        code);
  }

  public boolean companyHasBundleForPermission(UUID company, String code) {
    return yes(
        """
        select exists(
          select 1 from permissions p
          where p.code=? and p.is_active
            and (not exists(select 1 from permission_bundle_permissions bp where bp.permission_code=p.code)
              or exists(select 1 from permission_bundle_permissions bp
                join company_bundles cb on cb.bundle_id=bp.bundle_id
                join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
                where bp.permission_code=p.code and cb.company_id=? and cb.disabled_at is null))
        )
        """,
        code,
        company);
  }

  public List<String> companyPermissions(UUID user, UUID company) {
    return jdbc.queryForList(
        """
        select distinct p.code from users u
        join company_memberships m on m.user_id=u.id and m.status='ACTIVE' and m.left_at is null
        join companies c on c.id=m.company_id and c.status='ACTIVE'
        join permissions p on p.scope='COMPANY' and p.is_active
        where u.id=? and u.status='ACTIVE' and c.id=?
        and (not exists(select 1 from permission_bundle_permissions bp where bp.permission_code=p.code)
          or exists(select 1 from permission_bundle_permissions bp join company_bundles cb on cb.bundle_id=bp.bundle_id
            join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
            where bp.permission_code=p.code and cb.company_id=c.id and cb.disabled_at is null))
        and (c.owner_user_id=u.id or exists(select 1 from company_member_roles mr
          join company_roles r on r.id=mr.role_id and r.company_id=c.id and r.status='ACTIVE'
          join company_role_permissions rp on rp.role_id=r.id and rp.permission_code=p.code
          where mr.membership_id=m.id and mr.company_id=c.id))
        order by p.code
        """,
        String.class,
        user,
        company);
  }

  public Map<UUID, List<String>> workspacePermissionsByWorkspace(UUID user, UUID company) {
    Map<UUID, List<String>> result = new HashMap<>();
    jdbc.query(
        """
        select distinct w.id as workspace_id, p.code from users u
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
        where u.id=? and u.status='ACTIVE' and c.id=?
        and (p.code<>'WORKSPACE:settings.manage' or c.id=w.owner_company_id)
        and exists(select 1 from permission_bundle_permissions bp join company_bundles cb on cb.bundle_id=bp.bundle_id
          join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
          where bp.permission_code=p.code and cb.company_id=c.id and cb.disabled_at is null)
        order by w.id, p.code
        """,
        (org.springframework.jdbc.core.RowCallbackHandler)
            rs ->
                result
                    .computeIfAbsent(rs.getObject("workspace_id", UUID.class), k -> new ArrayList<>())
                    .add(rs.getString("code")),
        user,
        company);
    return result;
  }

  public Optional<CompanyActor> currentCompany(UUID user) {
    return jdbc
        .query(
            """
            select c.id,m.id membership_id,c.owner_user_id=? is_owner from companies c
            join company_memberships m on m.company_id=c.id and m.status='ACTIVE' and m.left_at is null
            join users u on u.id=m.user_id and u.status='ACTIVE'
            where u.id=? and c.status='ACTIVE'
            """,
            (rs, n) ->
                new CompanyActor(
                    rs.getObject("id", UUID.class),
                    rs.getObject("membership_id", UUID.class),
                    rs.getBoolean("is_owner")),
            user,
            user)
        .stream()
        .findFirst();
  }

  public boolean member(UUID user, UUID company) {
    return currentCompany(user).map(c -> c.companyId().equals(company)).orElse(false);
  }

  public Optional<UUID> participation(UUID company, UUID workspace) {
    return jdbc
        .query(
            "select id from workspace_companies where company_id=? and workspace_id=? and"
                + " status='ACTIVE' and left_at is null",
            (rs, n) -> rs.getObject(1, UUID.class),
            company,
            workspace)
        .stream()
        .findFirst();
  }

  public List<String> systemRoles(UUID user) {
    return jdbc.queryForList(
        "select r.code from system_roles r join user_system_roles ur on ur.role_id=r.id where"
            + " ur.user_id=? and r.status='ACTIVE' order by r.code",
        String.class,
        user);
  }

  public List<Map<String, Object>> permissionCatalog() {
    return jdbc.queryForList(
        """
        select p.code,p.scope,p.description,b.code as bundle_code
        from permissions p
        left join permission_bundle_permissions bp on bp.permission_code=p.code
        left join permission_bundles b on b.id=bp.bundle_id
        where p.is_active
        order by p.scope,p.code
        """);
  }

  public List<String> bundles(UUID company) {
    return jdbc.queryForList(
        "select b.code from permission_bundles b join company_bundles cb on cb.bundle_id=b.id where"
            + " cb.company_id=? and cb.disabled_at is null and b.status='ACTIVE' order by b.code",
        String.class,
        company);
  }

  public List<Map<String, Object>> workspaceSummary(
      UUID user, UUID company, boolean canManagePeople) {
    return jdbc.queryForList(
        """
        select w.id,w.name,wc.id workspace_company_id
        from workspaces w
        join workspace_companies wc on wc.workspace_id=w.id
        where wc.company_id=? and wc.status='ACTIVE' and wc.left_at is null and w.status='ACTIVE'
        and (? or exists(
          select 1 from workspace_memberships wm
          join company_memberships cm on cm.id=wm.company_membership_id
          where wm.workspace_company_id=wc.id and cm.user_id=? and cm.company_id=wc.company_id
            and cm.status='ACTIVE' and cm.left_at is null and wm.status='ACTIVE'))
        order by w.created_at
        """,
        company,
        canManagePeople,
        user);
  }

  public boolean validPermission(String code, String scope) {
    return yes(
        "select exists(select 1 from permissions where code=? and scope=? and is_active)",
        code,
        scope);
  }

  public boolean withinCeiling(UUID participation, String code) {
    return yes(
        "select exists(select 1 from workspace_company_permissions where workspace_company_id=? and"
            + " permission_code=?)",
        participation,
        code);
  }

  public boolean tripOrganizer(UUID trip, UUID company, boolean supplierArranged) {
    return yes(
"""
select exists(select 1 from trips t where t.id=? and t.organizer_company_id=? and t.status not in ('COMPLETED','CANCELLED') and
(t.organizer_company_id=t.pickup_supplier_company_id or (not ? and not exists(select 1 from trip_batches tb join batches b on b.id=tb.batch_id join supply_orders o on o.id=b.order_id where tb.trip_id=t.id and tb.released_at is null and o.shipping_responsibility<>'BUYER_PICKUP'))))
""",
        trip,
        company,
        supplierArranged);
  }

  public boolean tripCompany(UUID trip, UUID company, String role) {
    return yes(
        "select exists(select 1 from trips where id=? and "
            + (role.equals("ORGANIZER") ? "organizer_company_id" : "carrier_company_id")
            + "=?)",
        trip,
        company);
  }

  public boolean tripDriverAt(UUID trip, UUID company, UUID member, String state) {
    return yes(
"""
select exists(select 1 from trips t join trip_assignments a on a.trip_id=t.id and a.ended_at is null join company_memberships m on m.id=a.driver_membership_id and m.status='ACTIVE' and m.left_at is null where t.id=? and t.carrier_company_id=? and a.carrier_company_id=t.carrier_company_id and a.driver_membership_id=? and t.status=? and (t.selection_method='INTERNAL' or exists(select 1 from transport_awards w where w.trip_id=t.id and w.transporter_company_id=t.carrier_company_id and w.status='ACTIVE')))
""",
        trip,
        company,
        member,
        state);
  }

  public boolean tripDriverView(UUID trip, UUID member) {
    return yes(
        "select exists(select 1 from trip_assignments a join trips t on t.id=a.trip_id where"
            + " a.trip_id=? and a.driver_membership_id=? and (a.ended_at is null or"
            + " (t.status='COMPLETED' and a.ended_at=t.completed_at)))",
        trip,
        member);
  }

  public boolean workspaceTripPending(UUID trip, UUID workspace) {
    return yes(
        "select exists(select 1 from trip_stops where trip_id=? and workspace_id=? and status in"
            + " ('PENDING','ARRIVED'))",
        trip,
        workspace);
  }

  public boolean tripCarrier(UUID trip, UUID company) {
    return yes(
        """
        select exists(select 1 from trips t where t.id=? and t.carrier_company_id=?
          and t.status in ('CARRIER_ASSIGNED','IN_TRANSIT') and (t.selection_method='INTERNAL'
          or exists(select 1 from transport_awards a where a.trip_id=t.id and a.transporter_company_id=t.carrier_company_id and a.status='ACTIVE')))
        """,
        trip,
        company);
  }

  public boolean workspaceTrip(UUID trip, UUID workspace) {
    return yes(
        "select exists(select 1 from trip_stops where trip_id=? and workspace_id=? and"
            + " status<>'CANCELLED')",
        trip,
        workspace);
  }

  public Set<UUID> usersForCompany(UUID company, String code) {
    return new HashSet<>(
        jdbc.queryForList(
"""
select distinct u.id from users u
        join company_memberships m on m.user_id=u.id and m.status='ACTIVE' and m.left_at is null
        join companies c on c.id=m.company_id and c.status='ACTIVE'
        join permissions p on p.code=? and p.scope='COMPANY' and p.is_active
        where u.status='ACTIVE' and c.id=?
        and (not exists(select 1 from permission_bundle_permissions bp where bp.permission_code=p.code)
          or exists(select 1 from permission_bundle_permissions bp join company_bundles cb on cb.bundle_id=bp.bundle_id
            join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
            where bp.permission_code=p.code and cb.company_id=c.id and cb.disabled_at is null))
        and (c.owner_user_id=u.id or exists(select 1 from company_member_roles mr
          join company_roles r on r.id=mr.role_id and r.company_id=c.id and r.status='ACTIVE'
          join company_role_permissions rp on rp.role_id=r.id and rp.permission_code=p.code
          where mr.membership_id=m.id and mr.company_id=c.id))
""",
            UUID.class,
            code,
            company));
  }

  public Set<UUID> usersForWorkspace(UUID workspace, String code, boolean ownerOnly) {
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
        where u.status='ACTIVE' and w.id=? and p.code=?
        and (p.code<>'WORKSPACE:settings.manage' or c.id=w.owner_company_id)
        and exists(select 1 from permission_bundle_permissions bp join company_bundles cb on cb.bundle_id=bp.bundle_id
          join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
          where bp.permission_code=p.code and cb.company_id=c.id and cb.disabled_at is null) and (not ? or c.id=w.owner_company_id)
""",
            UUID.class,
            workspace,
            code,
            ownerOnly));
  }

  private boolean yes(String sql, Object... args) {
    return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, args));
  }

  public boolean workspaceCompanyMember(UUID user, UUID workspace) {
    return yes(
        """
        select exists(select 1 from users u
        join company_memberships cm on cm.user_id=u.id and cm.status='ACTIVE' and cm.left_at is null
        join companies c on c.id=cm.company_id and c.status='ACTIVE'
        join workspace_companies wc on wc.company_id=c.id and wc.status='ACTIVE' and wc.left_at is null
        join workspaces w on w.id=wc.workspace_id and w.status='ACTIVE'
        where u.id=? and u.status='ACTIVE' and w.id=?
        and (
          exists(select 1 from workspace_memberships wm
            where wm.workspace_company_id=wc.id and wm.company_membership_id=cm.id and wm.status='ACTIVE')
          or exists(select 1 from permissions p
            where p.code='COMPANY:workspace.join' and p.scope='COMPANY' and p.is_active
              and (c.owner_user_id=u.id or exists(select 1 from company_member_roles mr
                join company_roles r on r.id=mr.role_id and r.company_id=c.id and r.status='ACTIVE'
                join company_role_permissions rp on rp.role_id=r.id and rp.permission_code=p.code
                where mr.membership_id=cm.id and mr.company_id=c.id)))
        ))
        """,
        user,
        workspace);
  }
}
