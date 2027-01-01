package com.supplytrace.modules.company.infrastructure;

import com.supplytrace.modules.company.api.CompanyDtos.DiscoveryItem;
import com.supplytrace.modules.company.api.CompanyDtos.MyJoinRequest;
import com.supplytrace.shared.exception.BusinessRuleException;
import com.supplytrace.shared.exception.ResourceNotFoundException;
import com.supplytrace.shared.web.PageResponse;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CompanyOperationsRepository {
  private final JdbcTemplate jdbc;
  private final NamedParameterJdbcTemplate named;

  public PageResponse<DiscoveryItem> discover(UUID userId, String q, Pageable page) {
    String search = q == null ? "" : q.trim();
    if (search.length() > 254) throw new BusinessRuleException("Search query is too long.");
    Map<String, Object> args = new HashMap<>();
    args.put("user", userId);
    String from = " from companies c";
    String where = " where c.status='ACTIVE'";
    if (!search.isEmpty()) {
      args.put(
          "pattern", "%" + search.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
      args.put("query", search.toLowerCase(Locale.ROOT));
      where +=
          " and (c.name ilike :pattern escape '!' or coalesce(c.tax_code,'') ilike :pattern"
              + " escape '!' or c.id::text=:query)";
    }
    long total = named.queryForObject("select count(*)" + from + where, args, Long.class);
    args.put("limit", page.getPageSize());
    args.put("offset", page.getOffset());
    var content =
        named.query(
            """
            select c.id,c.name,c.tax_code,c.created_at,
              (select count(*) from company_memberships m where m.company_id=c.id
                and m.status='ACTIVE' and m.left_at is null) as member_count,
              array(select b.code from company_bundles cb
                join permission_bundles b on b.id=cb.bundle_id and b.status='ACTIVE'
                where cb.company_id=c.id and cb.disabled_at is null order by b.code) as bundles,
              coalesce(
                (select m.status from company_memberships m where m.company_id=c.id
                  and m.user_id=:user and m.left_at is null and m.status in ('ACTIVE','SUSPENDED')),
                case when exists(select 1 from company_join_requests r where r.company_id=c.id
                  and r.user_id=:user and r.status='PENDING') then 'PENDING' else 'NONE' end
              ) as relation_status
            """
                + from
                + where
                + " order by c.created_at desc,c.id asc limit :limit offset :offset",
            args,
            (r, n) -> {
              var array = r.getArray("bundles");
              List<String> bundles = List.of((String[]) array.getArray());
              array.free();
              return new DiscoveryItem(
                  r.getObject("id", UUID.class),
                  r.getString("name"),
                  r.getString("tax_code"),
                  r.getTimestamp("created_at").toInstant(),
                  r.getLong("member_count"),
                  bundles,
                  r.getString("relation_status"));
            });
    return new PageResponse<>(
        content,
        page.getPageNumber(),
        page.getPageSize(),
        total,
        (int) ((total + page.getPageSize() - 1) / page.getPageSize()));
  }

  public PageResponse<MyJoinRequest> myJoinRequests(UUID userId, Pageable page) {
    String from =
        " from company_join_requests r join companies c on c.id=r.company_id where r.user_id=?";
    long total = jdbc.queryForObject("select count(*)" + from, Long.class, userId);
    var content =
        jdbc.query(
            "select r.id,r.company_id,c.name as company_name,c.tax_code,r.message,r.status,"
                + "r.created_at,r.reviewed_at"
                + from
                + " order by r.created_at desc,r.id asc limit ? offset ?",
            (r, n) -> {
              var reviewedAt = r.getTimestamp("reviewed_at");
              return new MyJoinRequest(
                  r.getObject("id", UUID.class),
                  r.getObject("company_id", UUID.class),
                  r.getString("company_name"),
                  r.getString("tax_code"),
                  r.getString("message"),
                  r.getString("status"),
                  r.getTimestamp("created_at").toInstant(),
                  reviewedAt == null ? null : reviewedAt.toInstant());
            },
            userId,
            page.getPageSize(),
            page.getOffset());
    return new PageResponse<>(
        content,
        page.getPageNumber(),
        page.getPageSize(),
        total,
        (int) ((total + page.getPageSize() - 1) / page.getPageSize()));
  }

  public boolean attached(UUID user) {
    return exists(
        "select exists(select 1 from company_memberships where user_id=? and left_at is null)",
        user);
  }

  public UUID addMember(UUID company, UUID user) {
    UUID member = UUID.randomUUID();
    jdbc.update(
        "insert into company_memberships(id,company_id,user_id,status,joined_at) values"
            + " (?,?,?,'ACTIVE',current_timestamp)",
        member,
        company,
        user);
    return member;
  }

  public void ownerRole(UUID company, UUID member, UUID user) {
    UUID role = UUID.randomUUID();
    jdbc.update(
        "insert into company_roles(id,company_id,name,is_system_default,created_by) values (?,?,"
            + " 'Company Owner',true,?)",
        role,
        company,
        user);
    jdbc.update(
        "insert into company_role_permissions(role_id,permission_code) select ?,p.code from"
            + " permissions p where p.scope='COMPANY' and p.is_active and not exists(select 1 from"
            + " permission_bundle_permissions bp where bp.permission_code=p.code)",
        role);
    jdbc.update(
        "insert into company_member_roles(company_id,membership_id,role_id,assigned_by) values"
            + " (?,?,?,?)",
        company,
        member,
        role,
        user);
  }

  public UUID request(UUID company, UUID user, String message) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "insert into company_join_requests(id,company_id,user_id,message) values (?,?,?,?)",
        id,
        company,
        user,
        message);
    return id;
  }

  public Map<String, Object> requestRow(UUID company, UUID request, boolean lock) {
    return one(
        "select id,user_id,status from company_join_requests where company_id=? and id=?"
            + (lock ? " for update" : ""),
        company,
        request);
  }

  public void review(UUID request, String status, UUID actor) {
    jdbc.update(
        "update company_join_requests set status=?,reviewed_by=?,reviewed_at=current_timestamp"
            + " where id=?",
        status,
        actor,
        request);
  }

  public Map<String, Object> member(UUID company, UUID membership) {
    return one(
        "select id,user_id,status,left_at from company_memberships where company_id=? and id=? for"
            + " update",
        company,
        membership);
  }

  public UUID currentMembership(UUID company, UUID user) {
    return (UUID)
        one(
                "select id from company_memberships where company_id=? and user_id=? and left_at is"
                    + " null for update",
                company,
                user)
            .get("id");
  }

  public void memberStatus(UUID member, String status) {
    jdbc.update(
        "update company_memberships set status=?,left_at=case when ?='LEFT' then current_timestamp"
            + " else null end,version=version+1 where id=?",
        status,
        status,
        member);
    if ("LEFT".equals(status))
      jdbc.update(
          "update workspace_memberships set status='REVOKED' where company_membership_id=?",
          member);
  }

  public boolean enabledBundle(UUID company, String code) {
    return exists(
        "select exists(select 1 from company_bundles cb join permission_bundles b on"
            + " b.id=cb.bundle_id where cb.company_id=? and cb.disabled_at is null and b.code=? and"
            + " b.status='ACTIVE')",
        company,
        code);
  }

  public List<Map<String, Object>> bundles(UUID company) {
    return jdbc.queryForList(
        "select b.code,b.name,exists(select 1 from company_bundles cb where cb.company_id=? and"
            + " cb.bundle_id=b.id and cb.disabled_at is null) enabled from permission_bundles b"
            + " where b.status='ACTIVE' order by b.code",
        company);
  }

  public void enable(UUID company, String code, UUID actor) {
    jdbc.update(
        "insert into company_bundles(id,company_id,bundle_id,changed_by) select ?,?,id,? from"
            + " permission_bundles where code=? and status='ACTIVE' and not exists(select 1 from"
            + " company_bundles cb where cb.company_id=? and cb.bundle_id=permission_bundles.id and"
            + " cb.disabled_at is null)",
        UUID.randomUUID(),
        company,
        actor,
        code,
        company);
  }

  public void disable(UUID company, String code) {
    jdbc.update(
        "update company_bundles set disabled_at=current_timestamp where company_id=? and"
            + " bundle_id=(select id from permission_bundles where code=?) and disabled_at is null",
        company,
        code);
  }

  public boolean hasOpenWork(UUID company, String bundle) {
    return switch (bundle) {
      case "DISTRIBUTION" ->
          exists(
              "select exists(select 1 from workspaces where owner_company_id=? and"
                  + " status<>'ARCHIVED')",
              company);
      case "TRANSPORT" ->
          exists(
"""
select exists(select 1 from trips where carrier_company_id=? and status not in ('COMPLETED','CANCELLED'))
or exists(select 1 from transport_invitations i join trips t on t.id=i.trip_id where i.transporter_company_id=? and i.status='PENDING' and i.expires_at>clock_timestamp() and t.status='OPEN_DIRECT')
or exists(select 1 from transport_bids b join trips t on t.id=b.trip_id where b.transporter_company_id=? and b.status='SUBMITTED' and t.status in ('OPEN_FOR_BIDDING','BIDDING_CLOSED'))
""",
              company,
              company,
              company);
      case "SUPPLY" ->
          exists(
"""
              select exists(select 1 from batches where supplier_company_id=? and status not in ('RECEIVED','REJECTED_ON_DELIVERY','CANCELLED'))
              or exists(select 1 from supply_awards a join supply_orders o on o.id=a.order_id where a.supplier_company_id=? and a.status='ACTIVE' and o.status not in ('COMPLETED','CANCELLED'))
or exists(select 1 from supply_invitations i join supply_orders o on o.id=i.order_id where i.supplier_company_id=? and i.status='PENDING' and i.expires_at>clock_timestamp() and o.status='OPEN_DIRECT')
or exists(select 1 from supply_bids b join supply_orders o on o.id=b.order_id where b.supplier_company_id=? and b.status='SUBMITTED' and o.status in ('OPEN_FOR_BIDDING','BIDDING_CLOSED'))
""",
              company,
              company,
              company,
              company);
      default -> true;
    };
  }

  public PageResponse<Map<String, Object>> members(UUID company, Pageable page) {
    var members =
        page(
            "select m.id,m.user_id,m.status,m.joined_at,m.left_at,u.email,u.full_name from"
                + " company_memberships m join users u on u.id=m.user_id where m.company_id=? order"
                + " by m.joined_at,m.id",
            "select count(*) from company_memberships where company_id=?",
            company,
            page);
    if (members.content().isEmpty()) return members;

    String slots = String.join(",", Collections.nCopies(members.content().size(), "?"));
    List<Object> args = new ArrayList<>();
    args.add(company);
    members.content().forEach(member -> args.add(member.get("id")));
    Map<UUID, List<Map<String, Object>>> roles = new HashMap<>();
    for (var row :
        jdbc.queryForList(
            "select mr.membership_id,r.id,r.name,r.status,r.is_system_default"
                + " from company_member_roles mr join company_roles r"
                + " on r.id=mr.role_id and r.company_id=mr.company_id"
                + " where mr.company_id=? and mr.membership_id in ("
                + slots
                + ")"
                + " order by r.is_system_default desc,r.name,r.id",
            args.toArray())) {
      UUID membership = (UUID) row.get("membership_id");
      var role = new LinkedHashMap<String, Object>(row);
      role.remove("membership_id");
      roles.computeIfAbsent(membership, ignored -> new ArrayList<>()).add(role);
    }
    var content =
        members.content().stream()
            .map(
                member -> {
                  Map<String, Object> enriched = new LinkedHashMap<>(member);
                  enriched.put("roles", roles.getOrDefault((UUID) member.get("id"), List.of()));
                  return enriched;
                })
            .toList();
    return new PageResponse<>(
        content, members.page(), members.size(), members.totalElements(), members.totalPages());
  }

  public PageResponse<Map<String, Object>> requests(UUID company, Pageable page) {
    return page(
        "select"
            + " r.id,r.user_id,r.message,r.status,r.created_at,r.reviewed_by,r.reviewed_at,u.full_name"
            + " from company_join_requests r join users u on u.id=r.user_id where r.company_id=?"
            + " and r.status='PENDING'"
            + " order by r.created_at,r.id",
        "select count(*) from company_join_requests r where r.company_id=? and r.status='PENDING'",
        company,
        page);
  }

  private PageResponse<Map<String, Object>> page(
      String sql, String count, UUID company, Pageable page) {
    long total = jdbc.queryForObject(count, Long.class, company);
    return new PageResponse<>(
        jdbc.queryForList(sql + " limit ? offset ?", company, page.getPageSize(), page.getOffset()),
        page.getPageNumber(),
        page.getPageSize(),
        total,
        (int) ((total + page.getPageSize() - 1) / page.getPageSize()));
  }

  private Map<String, Object> one(String sql, Object... args) {
    var rows = jdbc.queryForList(sql, args);
    if (rows.isEmpty()) throw new ResourceNotFoundException("Company resource was not found.");
    return rows.getFirst();
  }

  private boolean exists(String sql, Object... args) {
    return Boolean.TRUE.equals(jdbc.queryForObject(sql, Boolean.class, args));
  }
}
