package com.supplytrace.modules.admin.infrastructure;

import com.supplytrace.modules.admin.api.AdminDtos.*;
import com.supplytrace.shared.exception.BadRequestException;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import java.sql.*;
import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.ObjectMapper;

@Repository
@RequiredArgsConstructor
public class AdminQueryRepository {
  private final NamedParameterJdbcTemplate jdbc;
  private final ObjectMapper json;
  private final AuditLogEnricher auditEnricher;

  private static Instant instant(ResultSet r, String field) throws SQLException {
    var t = r.getTimestamp(field);
    return t == null ? null : t.toInstant();
  }

  private String filter(
      String status,
      String keyword,
      Set<String> statuses,
      String keywordColumns,
      Map<String, Object> args) {
    String where = " where true";
    if (status != null) {
      if (!statuses.contains(status)) throw new BadRequestException("Unknown status.");
      where += " and x.status=:status";
      args.put("status", status);
    }
    String q = Pageables.normalizeSearch(keyword);
    if (q != null) {
      args.put("keyword", "%" + Pageables.escapeLike(q) + "%");
      where += " and (" + keywordColumns + ")";
    }
    return where;
  }

  public PageResponse<CompanyView> companies(String status, String keyword, Pageable page) {
    Map<String, Object> args = new HashMap<>();
    String where =
        filter(
            status,
            keyword,
            Set.of("ACTIVE", "SUSPENDED", "ARCHIVED"),
            "x.name ilike :keyword escape '!' or x.tax_code ilike :keyword escape '!'",
            args);
    String tables = " from companies x join users u on u.id=x.owner_user_id";
    return page(
        "select x.*,u.email owner_email,u.full_name owner_full_name" + tables,
        "select count(*)" + tables,
        where,
        args,
        page,
        "x.created_at desc,x.id desc",
        (r, n) ->
            new CompanyView(
                r.getObject("id", UUID.class),
                r.getString("name"),
                r.getString("tax_code"),
                r.getObject("owner_user_id", UUID.class),
                r.getString("owner_email"),
                r.getString("owner_full_name"),
                r.getString("status"),
                instant(r, "created_at")));
  }

  public PageResponse<UserView> users(String status, String keyword, Pageable page) {
    Map<String, Object> args = new HashMap<>();
    String where =
        filter(
            status,
            keyword,
            Set.of("ACTIVE", "SUSPENDED", "DISABLED"),
            "x.email ilike :keyword escape '!' or x.full_name ilike :keyword escape '!'",
            args);
    String tables =
        " from users x left join company_memberships m on m.user_id=x.id and m.left_at is null left"
            + " join companies c on c.id=m.company_id";
    String select =
        """
select x.id,x.email,x.full_name,x.status,x.email_verified_at,x.created_at,c.id company_id,c.name company_name,
array(select r.code from user_system_roles ur join system_roles r on r.id=ur.role_id
  where ur.user_id=x.id and r.status='ACTIVE' order by r.code) system_roles
""";
    return page(
        select + tables,
        "select count(*)" + tables,
        where,
        args,
        page,
        "x.created_at desc,x.id desc",
        (r, n) -> {
          var array = r.getArray("system_roles");
          List<String> roles = array == null ? List.of() : List.of((String[]) array.getArray());
          if (array != null) array.free();
          return new UserView(
              r.getObject("id", UUID.class),
              r.getString("email"),
              r.getString("full_name"),
              r.getString("status"),
              instant(r, "email_verified_at"),
              r.getObject("company_id", UUID.class),
              r.getString("company_name"),
              roles,
              instant(r, "created_at"));
        });
  }

  public PageResponse<AuditView> audits(AuditFilter f, Pageable page) {
    return audits(f, page, true);
  }

  public PageResponse<AuditView> companyAudits(AuditFilter f, Pageable page) {
    if (f.companyId() == null) throw new BadRequestException("Company scope is required.");
    return audits(f, page, false);
  }

  private PageResponse<AuditView> audits(AuditFilter f, Pageable page, boolean searchCompanyId) {
    Pageables.range(f.from(), f.to());
    Map<String, Object> args = new HashMap<>();
    StringBuilder where = new StringBuilder(" where true");
    add(where, args, "company_id", "company", f.companyId());
    add(where, args, "workspace_id", "workspace", f.workspaceId());
    add(where, args, "actor_user_id", "actor", f.actorUserId());
    add(where, args, "action", "action", Pageables.normalizeSearch(f.action()));
    add(where, args, "entity_type", "entityType", Pageables.normalizeSearch(f.entityType()));
    add(where, args, "entity_id", "entity", f.entityId());
    String q = Pageables.normalizeSearch(f.q());
    if (Pageables.isUuid(q)) {
      args.put("qUuid", UUID.fromString(q));
      where.append(" and (x.actor_user_id=:qUuid or x.entity_id=:qUuid or x.workspace_id=:qUuid");
      if (searchCompanyId) where.append(" or x.company_id=:qUuid");
      where.append(")");
    } else if (q != null) {
      args.put("qPattern", "%" + Pageables.escapeLike(q) + "%");
      where.append(
          """
           and (exists(select 1 from users u where u.id=x.actor_user_id
             and (u.full_name ilike :qPattern escape '!' or u.email ilike :qPattern escape '!'))
             or x.action ilike :qPattern escape '!' or x.entity_type ilike :qPattern escape '!')
          """);
    }
    if (f.from() != null) {
      where.append(" and x.occurred_at>=:from");
      args.put("from", Timestamp.from(f.from()));
    }
    if (f.to() != null) {
      where.append(" and x.occurred_at<=:to");
      args.put("to", Timestamp.from(f.to()));
    }
    var result =
        page(
            "select x.* from audit_logs x",
            "select count(*) from audit_logs x",
            where.toString(),
            args,
            page,
            "x.occurred_at desc,x.id desc",
            (r, n) ->
                new AuditView(
                    r.getObject("id", UUID.class),
                    r.getObject("actor_user_id", UUID.class),
                    r.getObject("company_id", UUID.class),
                    r.getObject("workspace_id", UUID.class),
                    r.getString("action"),
                    r.getString("entity_type"),
                    r.getObject("entity_id", UUID.class),
                    json.readTree(r.getString("details")),
                    r.getString("correlation_id"),
                    instant(r, "occurred_at")));
    if (result.content().isEmpty()) return result;
    return new PageResponse<>(
        auditEnricher.enrich(result.content()),
        result.page(),
        result.size(),
        result.totalElements(),
        result.totalPages(),
        result.totalCapped());
  }

  private void add(
      StringBuilder where,
      Map<String, Object> args,
      String column,
      String parameter,
      Object value) {
    if (value != null) {
      where.append(" and x.").append(column).append("=:").append(parameter);
      args.put(parameter, value);
    }
  }

  private <T> PageResponse<T> page(
      String select,
      String count,
      String where,
      Map<String, Object> args,
      Pageable page,
      String order,
      RowMapper<T> mapper) {
    page = Pageables.sanitize(page, Sort.unsorted());
    args.put("limit", page.getPageSize());
    args.put("offset", page.getOffset());
    var rows =
        jdbc.query(
            select + where + " order by " + order + " limit :limit offset :offset", args, mapper);
    boolean capped = select.contains("from audit_logs");
    var result =
        Pageables.response(
            rows,
            page,
            () ->
                jdbc.queryForObject(
                    capped
                        ? "select count(*) from (select 1 from audit_logs x"
                            + where
                            + " limit 10001) t"
                        : count + where,
                    args,
                    Long.class));
    if (capped && result.totalElements() > 10000)
      return new PageResponse<>(
          rows,
          result.page(),
          result.size(),
          10000,
          (10000 + result.size() - 1) / result.size(),
          true);
    return result;
  }
}
