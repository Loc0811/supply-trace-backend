package com.supplytrace.modules.admin.infrastructure;

import com.supplytrace.modules.admin.api.AdminDtos.AuditView;
import com.supplytrace.shared.web.Pageables;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/** Resolves current display names for an already bounded audit page; never joins the audit scan. */
@Component
@RequiredArgsConstructor
public class AuditLogEnricher {
  private final NamedParameterJdbcTemplate jdbc;

  private record UserLabel(String name, String email) {
    String label() {
      return email == null || email.isBlank() ? name : name + " (" + email + ")";
    }
  }

  private enum Kind {
    USER(null),
    COMPANY(null),
    WORKSPACE(null),
    SESSION(null),
    TOPIC(null),
    COMPANY_REQUEST(
        """
select r.id,u.full_name label from company_join_requests r join users u on u.id=r.user_id where r.id in (:ids)
"""),
    COMPANY_MEMBER(
        """
select m.id,u.full_name label from company_memberships m join users u on u.id=m.user_id where m.id in (:ids)
"""),
    TRANSFER(
        """
        select t.id,f.full_name || ' → ' || u.full_name label from ownership_transfer_requests t
        join users f on f.id=t.from_user_id join users u on u.id=t.to_user_id where t.id in (:ids)
        """),
    COMPANY_ROLE("select id,name label from company_roles where id in (:ids)"),
    WORKSPACE_ROLE("select id,name label from workspace_roles where id in (:ids)"),
    WORKSPACE_REQUEST(
        """
select r.id,c.name label from workspace_join_requests r join companies c on c.id=r.company_id where r.id in (:ids)
"""),
    WORKSPACE_COMPANY(
        """
select wc.id,c.name label from workspace_companies wc join companies c on c.id=wc.company_id where wc.id in (:ids)
"""),
    WORKSPACE_MEMBER(
        """
select wm.id,u.full_name label from workspace_memberships wm
join company_memberships cm on cm.id=wm.company_membership_id join users u on u.id=cm.user_id where wm.id in (:ids)
"""),
    UNIT("select id,code || ' • ' || name label from units where id in (:ids)"),
    LOCATION("select id,name label from locations where id in (:ids)"),
    PRODUCT(
        """
        select id,code || ' • ' || name label,0 priority from supplier_products where id in (:ids)
        union all
        select id,code || ' • ' || name label,1 priority from workspace_products where id in (:ids)
        order by priority,id
        """),
    MAPPING(
        """
        select m.id,sp.code || ' → ' || coalesce(wp.code,'Chờ chọn khi duyệt') label
        from product_mappings m join supplier_products sp on sp.id=m.supplier_product_id
        left join workspace_products wp on wp.id=m.workspace_product_id where m.id in (:ids)
        """),
    CYCLE("select id,name label from production_cycles where id in (:ids)"),
    ACTIVITY_TYPE("select id,name label from activity_types where id in (:ids)"),
    ACTIVITY_VERSION(
        """
select v.id,t.name || ' (v' || v.version_number || ')' label
from activity_type_versions v join activity_types t on t.id=v.activity_type_id where v.id in (:ids)
"""),
    JOURNAL(
        """
        select j.id,'Nhật ký — ' || c.name label from production_journals j
        join production_cycles c on c.id=j.production_cycle_id where j.id in (:ids)
        """),
    CERTIFICATE(
        """
select c.id,r.name || case when nullif(trim(r.number),'') is null then '' else ' • ' || r.number end label
from certificates c left join lateral (
  select name,number from certificate_revisions r where r.certificate_id=c.id
  order by r.revision_number desc,r.id desc limit 1
) r on true where c.id in (:ids)
"""),
    EXTRACTION(
        """
select j.id,f.original_name label from document_extraction_jobs j join files f on f.id=j.file_id where j.id in (:ids)
"""),
    FILE("select id,original_name label from files where id in (:ids)"),
    ORDER("select id,code label from supply_orders where id in (:ids)"),
    INVITATION(
        """
select i.id,o.code || ' — ' || c.name label from supply_invitations i
join supply_orders o on o.id=i.order_id join companies c on c.id=i.supplier_company_id where i.id in (:ids)
"""),
    AWARD(
        """
select a.id,o.code || ' — ' || c.name label from supply_awards a
join supply_orders o on o.id=a.order_id join companies c on c.id=a.supplier_company_id where a.id in (:ids)
"""),
    BATCH("select id,code label from batches where id in (:ids)"),
    TRIP("select id,code label from trips where id in (:ids)"),
    VEHICLE("select id,plate_number label from vehicles where id in (:ids)"),
    RECEIPT(
        """
select r.id,'Phiếu nhận lô ' || b.code label from goods_receipts r join batches b on b.id=r.batch_id where r.id in (:ids)
"""),
    TRACE(
        """
select p.id,'Truy xuất lô ' || b.code label from trace_publications p join batches b on b.id=p.batch_id where p.id in (:ids)
""");

    private final String sql;

    Kind(String sql) {
      this.sql = sql;
    }
  }

  public List<AuditView> enrich(List<AuditView> rows) {
    if (rows.isEmpty()) return rows;
    Set<UUID> userIds = new LinkedHashSet<>(),
        companyIds = new LinkedHashSet<>(),
        workspaceIds = new LinkedHashSet<>();
    Map<Kind, Set<UUID>> entities = new EnumMap<>(Kind.class);
    for (var row : rows) {
      add(userIds, row.actorUserId());
      add(companyIds, row.companyId());
      add(workspaceIds, row.workspaceId());
      add(userIds, detailId(row, "toUserId"));
      add(userIds, detailId(row, "fromUserId"));
      add(workspaceIds, detailId(row, "workspaceId"));
      add(
          entities.computeIfAbsent(Kind.BATCH, k -> new LinkedHashSet<>()),
          detailId(row, "batchId"));
      Kind kind = kind(row);
      if (kind == Kind.USER) add(userIds, row.entityId());
      else if (kind == Kind.COMPANY) add(companyIds, row.entityId());
      else if (kind == Kind.WORKSPACE) add(workspaceIds, row.entityId());
      else if (kind != null && kind.sql != null)
        add(entities.computeIfAbsent(kind, k -> new LinkedHashSet<>()), row.entityId());
    }
    Map<UUID, UserLabel> users = users(userIds);
    Map<UUID, String> companies =
        labels("select id,name label from companies where id in (:ids)", companyIds);
    Map<UUID, String> workspaces =
        labels("select id,name label from workspaces where id in (:ids)", workspaceIds);
    Map<Kind, Map<UUID, String>> entityLabels = new EnumMap<>(Kind.class);
    entities.forEach((kind, ids) -> entityLabels.put(kind, labels(kind.sql, ids)));

    return rows.stream()
        .map(
            row -> {
              UserLabel actor = users.get(row.actorUserId());
              Map<String, String> details = new LinkedHashMap<>();
              for (String key : List.of("toUserId", "fromUserId")) {
                UserLabel user = users.get(detailId(row, key));
                if (user != null) details.put(key, user.label());
              }
              UUID batch = detailId(row, "batchId");
              String batchCode = entityLabels.getOrDefault(Kind.BATCH, Map.of()).get(batch);
              if (batchCode != null) details.put("batchId", "Lô " + batchCode);
              String workspace = workspaces.get(detailId(row, "workspaceId"));
              if (workspace != null) details.put("workspaceId", workspace);
              return new AuditView(
                  row.id(),
                  row.actorUserId(),
                  row.companyId(),
                  row.workspaceId(),
                  row.action(),
                  row.entityType(),
                  row.entityId(),
                  row.details(),
                  row.correlationId(),
                  row.occurredAt(),
                  actor == null ? null : actor.name(),
                  actor == null ? null : actor.email(),
                  companies.get(row.companyId()),
                  workspaces.get(row.workspaceId()),
                  entityLabel(row, users, companies, workspaces, entityLabels),
                  details);
            })
        .toList();
  }

  private String entityLabel(
      AuditView row,
      Map<UUID, UserLabel> users,
      Map<UUID, String> companies,
      Map<UUID, String> workspaces,
      Map<Kind, Map<UUID, String>> labels) {
    Kind kind = kind(row);
    if (kind == null) return null;
    return switch (kind) {
      case USER -> users.containsKey(row.entityId()) ? users.get(row.entityId()).label() : null;
      case COMPANY -> companies.get(row.entityId());
      case WORKSPACE -> workspaces.get(row.entityId());
      case SESSION -> "Phiên đăng nhập";
      case TOPIC -> detailText(row, "topic");
      default -> labels.getOrDefault(kind, Map.of()).get(row.entityId());
    };
  }

  private Kind kind(AuditView row) {
    if (row.entityType() == null) return null;
    String action = row.action() == null ? "" : row.action();
    return switch (row.entityType()) {
      case "USER" -> Kind.USER;
      case "AUTH_SESSION" -> Kind.SESSION;
      case "COMPANY" -> Kind.COMPANY;
      case "COMPANY_JOIN_REQUEST" -> Kind.COMPANY_REQUEST;
      case "COMPANY_MEMBERSHIP" -> Kind.COMPANY_MEMBER;
      case "OWNERSHIP_TRANSFER" -> Kind.TRANSFER;
      case "COMPANY_ROLE" ->
          action.equals("MEMBER_ROLES_CHANGED") ? Kind.COMPANY_MEMBER : Kind.COMPANY_ROLE;
      case "WORKSPACE_ROLE" ->
          action.equals("MEMBER_ROLES_CHANGED") ? Kind.WORKSPACE_MEMBER : Kind.WORKSPACE_ROLE;
      case "WORKSPACE" ->
          switch (action) {
            case "WORKSPACE_JOIN_REQUESTED", "WORKSPACE_JOIN_APPROVED", "WORKSPACE_JOIN_REJECTED" ->
                Kind.WORKSPACE_REQUEST;
            case "WORKSPACE_CEILING_CHANGED",
                "WORKSPACE_COMPANY_REACTIVATED",
                "WORKSPACE_COMPANY_SUSPENDED",
                "WORKSPACE_COMPANY_REMOVED" ->
                Kind.WORKSPACE_COMPANY;
            case "WORKSPACE_MEMBER_ASSIGNED", "WORKSPACE_MEMBER_REVOKED" -> Kind.WORKSPACE_MEMBER;
            default -> Kind.WORKSPACE;
          };
      case "UNIT" -> Kind.UNIT;
      case "LOCATION" -> Kind.LOCATION;
      case "PRODUCT" -> Kind.PRODUCT;
      case "PRODUCT_MAPPING" -> Kind.MAPPING;
      case "PRODUCTION" ->
          action.startsWith("PRODUCTION_CYCLE_")
              ? Kind.CYCLE
              : action.startsWith("ACTIVITY_TYPE_")
                  ? Kind.ACTIVITY_TYPE
                  : action.equals("ACTIVITY_VERSION_CREATED") ? Kind.ACTIVITY_VERSION : null;
      case "JOURNAL" -> Kind.JOURNAL;
      case "CERTIFICATE" -> Kind.CERTIFICATE;
      case "EXTRACTION_JOB" -> Kind.EXTRACTION;
      case "FILE" -> Kind.FILE;
      case "SUPPLY_ORDER" -> Kind.ORDER;
      case "SUPPLY_INVITATION" -> Kind.INVITATION;
      case "SUPPLY_AWARD" -> Kind.AWARD;
      case "BATCH" -> Kind.BATCH;
      case "TRIP" -> Kind.TRIP;
      case "VEHICLE" -> Kind.VEHICLE;
      case "GOODS_RECEIPT" -> Kind.RECEIPT;
      case "TRACE_PUBLICATION" -> Kind.TRACE;
      case "KAFKA_TOPIC" -> Kind.TOPIC;
      default -> null;
    };
  }

  private Map<UUID, UserLabel> users(Set<UUID> ids) {
    Map<UUID, UserLabel> result = new HashMap<>();
    if (!ids.isEmpty())
      jdbc.query(
          "select id,full_name,email from users where id in (:ids)",
          Map.of("ids", ids),
          (RowCallbackHandler)
              r ->
                  result.put(
                      r.getObject("id", UUID.class),
                      new UserLabel(r.getString("full_name"), r.getString("email"))));
    return result;
  }

  private Map<UUID, String> labels(String sql, Collection<UUID> ids) {
    Map<UUID, String> result = new HashMap<>();
    if (!ids.isEmpty())
      jdbc.query(
          sql,
          Map.of("ids", ids),
          (RowCallbackHandler)
              r -> {
                String label = r.getString("label");
                if (label != null) result.putIfAbsent(r.getObject("id", UUID.class), label);
              });
    return result;
  }

  private void add(Set<UUID> ids, UUID id) {
    if (id != null) ids.add(id);
  }

  private UUID detailId(AuditView row, String key) {
    String value = detailText(row, key);
    return Pageables.isUuid(value) ? UUID.fromString(value) : null;
  }

  private String detailText(AuditView row, String key) {
    JsonNode details = row.details();
    if (details == null || !details.isObject()) return null;
    JsonNode value = details.get(key);
    return value != null && value.isString() ? value.asString() : null;
  }
}
