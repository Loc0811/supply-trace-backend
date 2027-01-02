package com.supplytrace.modules.access.infrastructure;

import com.supplytrace.modules.access.api.RoleDtos.View;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class RoleOperationsRepository {
  private final JdbcTemplate jdbc;

  public Set<String> permissions(boolean company, UUID role) {
    return new LinkedHashSet<>(
        jdbc.queryForList(
            "select permission_code from "
                + prefix(company)
                + "_role_permissions where role_id=? order by permission_code",
            String.class,
            role));
  }

  public Set<String> effectiveOwnerCompanyPermissions(UUID company) {
    return new LinkedHashSet<>(
        jdbc.queryForList(
            """
            select p.code from permissions p
            where p.scope='COMPANY' and p.is_active
              and (not exists(select 1 from permission_bundle_permissions bp where bp.permission_code=p.code)
                or exists(select 1 from permission_bundle_permissions bp
                  join company_bundles cb on cb.bundle_id=bp.bundle_id
                  join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
                  where bp.permission_code=p.code and cb.company_id=? and cb.disabled_at is null))
            order by p.code
            """,
            String.class,
            company));
  }

  public void permissions(boolean company, UUID role, Set<String> codes) {
    String table = prefix(company) + "_role_permissions";
    jdbc.update("delete from " + table + " where role_id=?", role);
    for (String code : codes)
      jdbc.update("insert into " + table + "(role_id,permission_code) values (?,?)", role, code);
  }

  public PageResponse<View> list(boolean company, UUID scope, Pageable page) {
    page = Pageables.sanitize(page, Sort.unsorted());
    String table = prefix(company) + "_roles",
        column = company ? "company_id" : "workspace_company_id";

    var roles =
        jdbc.query(
            "select id,name,status,"
                + (company ? "is_system_default" : "false")
                + " core from "
                + table
                + " where "
                + column
                + "=? order by name,id limit ? offset ?",
            (r, n) ->
                new View(
                    r.getObject("id", UUID.class),
                    r.getString("name"),
                    r.getString("status"),
                    r.getBoolean("core"),
                    Set.of()),
            scope,
            page.getPageSize(),
            page.getOffset());
    // One bulk permission read for the entire page, rather than lazy-loading one query per role.
    Map<UUID, Set<String>> rights = new HashMap<>();
    if (!roles.isEmpty()) {
      String slots = String.join(",", Collections.nCopies(roles.size(), "?"));
      jdbc.query(
          "select role_id,permission_code from "
              + prefix(company)
              + "_role_permissions where role_id in ("
              + slots
              + ")",
          (org.springframework.jdbc.core.RowCallbackHandler)
              r ->
                  rights
                      .computeIfAbsent(
                          r.getObject("role_id", UUID.class), k -> new LinkedHashSet<>())
                      .add(r.getString("permission_code")),
          roles.stream().map(View::id).toArray());
    }
    Set<String> ownerPerms =
        company && roles.stream().anyMatch(View::systemDefault)
            ? effectiveOwnerCompanyPermissions(scope)
            : Set.of();
    return Pageables.response(
        roles.stream()
            .map(
                r ->
                    new View(
                        r.id(),
                        r.name(),
                        r.status(),
                        r.systemDefault(),
                        company && r.systemDefault()
                            ? ownerPerms
                            : rights.getOrDefault(r.id(), Set.of())))
            .toList(),
        page,
        () ->
            jdbc.queryForObject(
                "select count(*) from " + table + " where " + column + "=?", Long.class, scope));
  }

  public UUID companyMember(UUID company, UUID member) {
    var rows =
        jdbc.queryForList(
            "select user_id from company_memberships where company_id=? and id=? and left_at is"
                + " null and status='ACTIVE' for update",
            company,
            member);
    if (rows.isEmpty()) throw new ResourceNotFoundException("Active company member was not found.");
    return (UUID) rows.getFirst().get("user_id");
  }

  public void workspaceMember(UUID participation, UUID member) {
    if (jdbc.queryForList(
            "select id from workspace_memberships where workspace_company_id=? and id=? and"
                + " status='ACTIVE' for update",
            participation,
            member)
        .isEmpty()) throw new ResourceNotFoundException("Active workspace member was not found.");
  }

  public void assign(boolean company, UUID scope, UUID member, Set<UUID> roles, UUID actor) {
    String table = prefix(company) + "_member_roles",
        memberColumn = company ? "membership_id" : "workspace_membership_id",
        scopeColumn = company ? "company_id" : "workspace_company_id";
    jdbc.update("delete from " + table + " where " + memberColumn + "=?", member);
    for (UUID role : roles)
      jdbc.update(
          "insert into "
              + table
              + "("
              + scopeColumn
              + ","
              + memberColumn
              + ",role_id,assigned_by) values (?,?,?,?)",
          scope,
          member,
          role,
          actor);
  }

  public UUID owner(UUID company) {
    return jdbc.queryForObject(
        "select owner_user_id from companies where id=?", UUID.class, company);
  }

  private String prefix(boolean company) {
    return company ? "company" : "workspace";
  }
}
