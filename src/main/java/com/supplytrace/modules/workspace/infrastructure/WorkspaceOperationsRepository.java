package com.supplytrace.modules.workspace.infrastructure;

import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class WorkspaceOperationsRepository {
  private final JdbcTemplate jdbc;
  private final NamedParameterJdbcTemplate named;

  public UUID addCompany(UUID workspace, UUID company) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into workspace_companies(id,workspace_id,company_id,status,joined_at) values"
            + " (?,?,?,'ACTIVE',current_timestamp)",
        id,
        workspace,
        company);
    return id;
  }

  public UUID addMember(UUID participation, UUID company, UUID member, UUID actor) {
    return addMember(participation, company, member, actor, false);
  }

  public UUID ensureMember(UUID participation, UUID company, UUID member, UUID actor) {
    return addMember(participation, company, member, actor, true);
  }

  private UUID addMember(
      UUID participation, UUID company, UUID member, UUID actor, boolean keepActive) {
    var existing =
        jdbc.queryForList(
            "select id,status from workspace_memberships where workspace_company_id=? and"
                + " company_membership_id=? for update",
            participation,
            member);
    if (!existing.isEmpty()) {
      var row = existing.getFirst();
      if ("ACTIVE".equals(row.get("status"))) {
        if (keepActive) return (UUID) row.get("id");
        throw new ConflictException("Employee is already assigned to this workspace.");
      }
      UUID id = (UUID) row.get("id");
      jdbc.update("delete from workspace_member_roles where workspace_membership_id=?", id);
      jdbc.update(
          "update workspace_memberships set"
              + " status='ACTIVE',assigned_by=?,assigned_at=current_timestamp where id=?",
          actor,
          id);
      return id;
    }
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into"
            + " workspace_memberships(id,workspace_company_id,company_id,company_membership_id,status,assigned_by)"
            + " values (?,?,?,?,'ACTIVE',?)",
        id,
        participation,
        company,
        member,
        actor);
    return id;
  }

  public void initializeOwner(UUID participation, UUID company, UUID companyMember, UUID actor) {
    jdbc.update(
        "insert into workspace_company_permissions(workspace_company_id,permission_code,granted_by)"
            + " select ?,code,? from permissions where scope='WORKSPACE' and is_active",
        participation,
        actor);
    UUID member = addMember(participation, company, companyMember, actor), role = UUID.randomUUID();
    jdbc.update(
        "insert into workspace_roles(id,workspace_company_id,name,created_by) values"
            + " (?,?,'Workspace Admin',?)",
        role,
        participation,
        actor);
    jdbc.update(
        "insert into workspace_role_permissions(role_id,permission_code) select ?,code from"
            + " permissions where scope='WORKSPACE' and is_active",
        role);
    jdbc.update(
        "insert into"
            + " workspace_member_roles(workspace_company_id,workspace_membership_id,role_id,assigned_by)"
            + " values (?,?,?,?)",
        participation,
        member,
        role,
        actor);
  }

  public UUID participantCompanyId(UUID workspace, UUID participation) {
    return (UUID)
        one(
                "select company_id from workspace_companies where workspace_id=? and id=?",
                workspace,
                participation)
            .get("company_id");
  }

  public boolean activeParticipant(UUID workspace, UUID company) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from workspace_companies where workspace_id=? and company_id=?"
                + " and status='ACTIVE')",
            Boolean.class,
            workspace,
            company));
  }

  public boolean participating(UUID company, UUID workspace) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from workspace_companies where company_id=? and workspace_id=?"
                + " and status<>'LEFT')",
            Boolean.class,
            company,
            workspace));
  }

  public UUID request(UUID workspace, UUID company, UUID actor, String message) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into workspace_join_requests(id,workspace_id,company_id,requested_by,message)"
            + " values (?,?,?,?,?)",
        id,
        workspace,
        company,
        actor,
        message);
    return id;
  }

  public boolean pendingRequest(UUID workspace, UUID company) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from workspace_join_requests where workspace_id=? and"
                + " company_id=? and status='PENDING')",
            Boolean.class,
            workspace,
            company));
  }

  public Map<String, Object> request(UUID workspace, UUID request, boolean lock) {
    return one(
        "select id,company_id,status,requested_by from workspace_join_requests where workspace_id=?"
            + " and id=?"
            + (lock ? " for update" : ""),
        workspace,
        request);
  }

  public Optional<UUID> activeCompanyMember(UUID company, UUID user) {
    return jdbc
        .queryForList(
            "select id from company_memberships where company_id=? and user_id=?"
                + " and status='ACTIVE' and left_at is null for update",
            UUID.class,
            company,
            user)
        .stream()
        .findFirst();
  }

  public List<String> permissions(UUID participation) {
    return jdbc.queryForList(
        "select permission_code from workspace_company_permissions where workspace_company_id=?"
            + " order by permission_code",
        String.class,
        participation);
  }

  public UUID approve(UUID workspace, UUID company) {
    var rows =
        jdbc.queryForList(
            "select id,status from workspace_companies where workspace_id=? and company_id=? for"
                + " update",
            workspace,
            company);
    if (rows.isEmpty()) return addCompany(workspace, company);
    var old = rows.getFirst();
    if (!"LEFT".equals(old.get("status")))
      throw new ConflictException("Company is already participating or suspended.");
    UUID id = (UUID) old.get("id");
    jdbc.update(
        "update workspace_companies set"
            + " status='ACTIVE',left_at=null,joined_at=current_timestamp,version=version+1 where"
            + " id=?",
        id);
    return id;
  }

  public void review(UUID request, boolean approved, UUID actor) {
    jdbc.update(
        "update workspace_join_requests set status=?,reviewed_by=?,reviewed_at=current_timestamp"
            + " where id=?",
        approved ? "APPROVED" : "REJECTED",
        actor,
        request);
  }

  public Map<String, Object> company(UUID workspace, UUID participation) {
    return one(
        "select id,company_id,status from workspace_companies where workspace_id=? and id=? for"
            + " update",
        workspace,
        participation);
  }

  public void ceiling(UUID participation, Set<String> permissions, UUID actor) {
    jdbc.update(
        "delete from workspace_company_permissions where workspace_company_id=?", participation);
    for (String code : permissions)
      jdbc.update(
          "insert into"
              + " workspace_company_permissions(workspace_company_id,permission_code,granted_by)"
              + " values (?,?,?)",
          participation,
          code,
          actor);
  }

  public void reactivate(UUID participation) {
    jdbc.update(
        "update workspace_companies set status='ACTIVE',version=version+1 where id=? and"
            + " status='SUSPENDED'",
        participation);
  }

  public void companyStatus(UUID participation, boolean remove) {
    jdbc.update(
        "update workspace_companies set status=?,left_at=case when ? then current_timestamp else"
            + " null end,version=version+1 where id=?",
        remove ? "LEFT" : "SUSPENDED",
        remove,
        participation);
    if (remove) {
      jdbc.update(
          "update workspace_memberships set status='REVOKED' where workspace_company_id=?",
          participation);
      jdbc.update(
          "delete from workspace_company_permissions where workspace_company_id=?", participation);
    }
  }

  public void requireEmployee(UUID company, UUID member) {
    one(
        "select id from company_memberships where company_id=? and id=? and status='ACTIVE' and"
            + " left_at is null for update",
        company,
        member);
  }

  public void revokeMember(UUID participation, UUID member) {
    var row =
        one(
            "select id from workspace_memberships where workspace_company_id=? and id=? for update",
            participation,
            member);
    jdbc.update("update workspace_memberships set status='REVOKED' where id=?", member);
  }

  public PageResponse<Map<String, Object>> list(
      UUID company, UUID membership, boolean canManagePeople, String q, String relation, Pageable page) {
    Pageables.allowed(relation, "relation", "owned", "partner");
    var args = new HashMap<String, Object>();
    args.put("company", company);
    String tables =
        " from workspaces w join companies c on c.id=w.owner_company_id join workspace_companies wc"
            + " on wc.workspace_id=w.id";
    String where =
        " where wc.company_id=:company and wc.status='ACTIVE' and wc.left_at is null and"
            + " w.status='ACTIVE'";
    if (!canManagePeople) {
      args.put("membership", membership);
      where +=
          " and exists(select 1 from workspace_memberships wm where wm.workspace_company_id=wc.id"
              + " and wm.company_membership_id=:membership and wm.status='ACTIVE')";
    }
    if ("owned".equals(relation)) where += " and w.owner_company_id=:company";
    if ("partner".equals(relation)) where += " and w.owner_company_id<>:company";
    String search = Pageables.normalizeSearch(q);
    if (search != null) {
      args.put("pattern", "%" + Pageables.escapeLike(search) + "%");
      where += " and (w.name ilike :pattern escape '!' or c.name ilike :pattern escape '!')";
    }
    return namedPage(
        "select w.id,w.name,w.description,w.status,w.owner_company_id,c.name as owner_company_name"
            + tables
            + where
            + " order by w.created_at desc,w.id desc",
        "select count(*)" + tables + where,
        args,
        page);
  }

  public PageResponse<Map<String, Object>> discover(UUID company, String q, Pageable page) {
    page = Pageables.sanitize(page, Sort.unsorted());
    String search = Pageables.normalizeSearch(q);
    Map<String, Object> args = new HashMap<>();
    args.put("company", company);
    String from = " from workspaces w join companies c on c.id=w.owner_company_id";
    String where =
        " where w.status='ACTIVE' and c.status='ACTIVE' and w.owner_company_id<>:company";
    if (Pageables.isUuid(search)) {
      args.put("uuid", UUID.fromString(search));
      where += " and w.id=:uuid";
    } else if (search != null) {
      // Bind the search and treat LIKE metacharacters as literal user input.
      args.put("pattern", "%" + Pageables.escapeLike(search) + "%");
      where +=
          " and (w.name ilike :pattern escape '!' or coalesce(w.description,'') ilike :pattern"
              + " escape '!' or c.name ilike :pattern escape '!')";
    }
    String countSql = "select count(*)" + from + where;
    args.put("limit", page.getPageSize());
    args.put("offset", page.getOffset());
    var content =
        named.queryForList(
            """
select w.id,w.name,w.description,w.owner_company_id,c.name as owner_company_name,w.created_at,
  (select count(*) from workspace_companies p where p.workspace_id=w.id and p.status='ACTIVE') as partner_count,
  coalesce(
    (select p.status from workspace_companies p where p.workspace_id=w.id and p.company_id=:company
      and p.left_at is null and p.status in ('ACTIVE','SUSPENDED')),
    case when exists(select 1 from workspace_join_requests r where r.workspace_id=w.id
      and r.company_id=:company and r.status='PENDING') then 'PENDING' else 'NONE' end
  ) as relation_status
"""
                + from
                + where
                + " order by w.created_at desc,w.id limit :limit offset :offset",
            args);
    return Pageables.response(
        content, page, () -> named.queryForObject(countSql, args, Long.class));
  }

  public PageResponse<Map<String, Object>> myJoinRequests(UUID company, Pageable page) {
    String from =
        " from workspace_join_requests r join workspaces w on w.id=r.workspace_id"
            + " join companies c on c.id=w.owner_company_id where r.company_id=?";
    return page(
        "select r.id,r.workspace_id,w.name as workspace_name,c.name as owner_company_name,"
            + "r.message,r.status,r.created_at,r.reviewed_at"
            + from
            + " order by r.created_at desc,r.id",
        "select count(*)" + from,
        company,
        page);
  }

  public PageResponse<Map<String, Object>> companies(
      UUID workspace, String q, String status, Pageable page) {
    Pageables.allowed(status, "status", "ACTIVE", "SUSPENDED", "LEFT");
    var args = new HashMap<String, Object>();
    args.put("scope", workspace);
    String tables = " from workspace_companies wc join companies c on c.id=wc.company_id",
        where = " where wc.workspace_id=:scope";
    String search = Pageables.normalizeSearch(q);
    if (search != null) {
      args.put("pattern", "%" + Pageables.escapeLike(search) + "%");
      where += " and (c.name ilike :pattern escape '!')";
    }
    if (status != null) {
      args.put("status", status);
      where += " and wc.status=:status";
    }
    var companies =
        namedPage(
            "select wc.id,wc.company_id,c.name,wc.status,wc.joined_at,wc.left_at"
                + tables
                + where
                + " order by wc.joined_at,wc.id",
            "select count(*)" + tables + where,
            args,
            page);
    if (companies.content().isEmpty()) return companies;
    String slots = String.join(",", Collections.nCopies(companies.content().size(), "?"));
    Map<UUID, List<String>> permissions = new HashMap<>();
    for (var row :
        jdbc.queryForList(
            "select workspace_company_id,permission_code from workspace_company_permissions"
                + " where workspace_company_id in ("
                + slots
                + ") order by permission_code",
            companies.content().stream().map(c -> c.get("id")).toArray())) {
      permissions
          .computeIfAbsent((UUID) row.get("workspace_company_id"), ignored -> new ArrayList<>())
          .add((String) row.get("permission_code"));
    }
    var enriched = withValues(companies, "permissions", permissions);
    var companyIds = companies.content().stream().map(c -> c.get("company_id")).distinct().toList();
    String companySlots = String.join(",", Collections.nCopies(companyIds.size(), "?"));
    Map<UUID, List<String>> bundles = new HashMap<>();
    for (var row :
        jdbc.queryForList(
            "select cb.company_id,b.code from company_bundles cb"
                + " join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'"
                + " where cb.disabled_at is null and cb.company_id in ("
                + companySlots
                + ") order by b.code",
            companyIds.toArray())) {
      bundles
          .computeIfAbsent((UUID) row.get("company_id"), ignored -> new ArrayList<>())
          .add((String) row.get("code"));
    }
    return withValues(enriched, "bundles", bundles, "company_id");
  }

  public PageResponse<Map<String, Object>> requests(UUID workspace, Pageable page) {
    return page(
        "select r.id,r.company_id,c.name,r.status,r.message,r.requested_by,r.created_at from"
            + " workspace_join_requests r join companies c on c.id=r.company_id where"
            + " r.workspace_id=? order by r.created_at,r.id",
        "select count(*) from workspace_join_requests where workspace_id=?",
        workspace,
        page);
  }

  public PageResponse<Map<String, Object>> members(
      UUID participation, String q, String status, Pageable page) {
    Pageables.allowed(status, "status", "ACTIVE", "REVOKED");
    var args = new HashMap<String, Object>();
    args.put("scope", participation);
    String
        tables =
            " from workspace_memberships wm join company_memberships cm on"
                + " cm.id=wm.company_membership_id join users u on u.id=cm.user_id",
        where = " where wm.workspace_company_id=:scope";
    String search = Pageables.normalizeSearch(q);
    if (search != null) {
      args.put("pattern", "%" + Pageables.escapeLike(search) + "%");
      where +=
          " and (u.full_name ilike :pattern escape '!' or exists(select 1 from"
              + " workspace_member_roles mr join workspace_roles r on r.id=mr.role_id where"
              + " mr.workspace_membership_id=wm.id and r.name ilike :pattern escape '!'))";
    }
    if (status != null) {
      args.put("status", status);
      where += " and wm.status=:status";
    }
    var members =
        namedPage(
            "select wm.id,wm.company_membership_id,cm.user_id,u.full_name,u.avatar_file_id,wm.status"
                + tables
                + where
                + " order by wm.assigned_at,wm.id",
            "select count(*)" + tables + where,
            args,
            page);
    if (members.content().isEmpty()) return members;
    String slots = String.join(",", Collections.nCopies(members.content().size(), "?"));
    Map<UUID, List<Map<String, Object>>> roles = new HashMap<>();
    for (var row :
        jdbc.queryForList(
            "select mr.workspace_membership_id,r.id,r.name,r.status from workspace_member_roles mr"
                + " join workspace_roles r on r.id=mr.role_id and"
                + " r.workspace_company_id=mr.workspace_company_id where mr.workspace_membership_id"
                + " in ("
                + slots
                + ") order by r.name,r.id",
            members.content().stream().map(m -> m.get("id")).toArray())) {
      UUID member = (UUID) row.get("workspace_membership_id");
      Map<String, Object> role = new LinkedHashMap<>(row);
      role.remove("workspace_membership_id");
      roles.computeIfAbsent(member, ignored -> new ArrayList<>()).add(role);
    }
    return withValues(members, "roles", roles);
  }

  private PageResponse<Map<String, Object>> withValues(
      PageResponse<Map<String, Object>> page, String field, Map<UUID, ? extends List<?>> values) {
    return withValues(page, field, values, "id");
  }

  private PageResponse<Map<String, Object>> withValues(
      PageResponse<Map<String, Object>> page,
      String field,
      Map<UUID, ? extends List<?>> values,
      String keyColumn) {
    var content =
        page.content().stream()
            .map(
                row -> {
                  Map<String, Object> enriched = new LinkedHashMap<>(row);
                  var value = values.get((UUID) row.get(keyColumn));
                  enriched.put(field, value == null ? List.of() : value);
                  return enriched;
                })
            .toList();
    return new PageResponse<>(
        content, page.page(), page.size(), page.totalElements(), page.totalPages());
  }

  private Map<String, Object> one(String sql, Object... args) {
    var rows = jdbc.queryForList(sql, args);
    if (rows.isEmpty()) throw new ResourceNotFoundException("Workspace resource was not found.");
    return rows.getFirst();
  }

  private PageResponse<Map<String, Object>> page(String sql, String count, UUID id, Pageable page) {
    page = Pageables.sanitize(page, Sort.unsorted());
    var rows =
        jdbc.queryForList(sql + " limit ? offset ?", id, page.getPageSize(), page.getOffset());
    return Pageables.response(rows, page, () -> jdbc.queryForObject(count, Long.class, id));
  }

  private PageResponse<Map<String, Object>> namedPage(
      String sql, String count, Map<String, Object> args, Pageable page) {
    page = Pageables.sanitize(page, Sort.unsorted());
    args.put("limit", page.getPageSize());
    args.put("offset", page.getOffset());
    var rows = named.queryForList(sql + " limit :limit offset :offset", args);
    return Pageables.response(rows, page, () -> named.queryForObject(count, args, Long.class));
  }
}
