package com.supplytrace.modules.trace.infrastructure;

import com.supplytrace.modules.trace.api.TraceDtos.Names;
import com.supplytrace.shared.exception.*;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TraceQueries {
  private final JdbcTemplate jdbc;
  private final NamedParameterJdbcTemplate named;

  public Map<String, Object> context(UUID batch) {
    var rows =
        jdbc.queryForList(
"""
select b.id,b.code,b.status,b.supplier_company_id,b.supplier_product_id,b.production_cycle_id,b.unit_id,b.order_id,o.workspace_id,o.workspace_product_id,o.product_snapshot,gr.received_at,gr.received_quantity,gr.trip_batch_id,c.trip_id,c.stop_id,c.loaded_at,t.carrier_company_id,w.owner_company_id distributor_company_id,u.code unit_code,u.name unit_name
from batches b join supply_orders o on o.id=b.order_id join workspaces w on w.id=o.workspace_id join units u on u.id=b.unit_id left join goods_receipts gr on gr.batch_id=b.id left join trip_batches c on c.id=gr.trip_batch_id left join trips t on t.id=c.trip_id where b.id=?
""",
            batch);
    if (rows.isEmpty())
      throw new ResourceNotFoundException("Batch was not found in this workspace.");
    return rows.getFirst();
  }

  public void lockPublicationContext(Map<String, Object> c, UUID actorCompany) {
    var companies = new TreeSet<UUID>();
    companies.add(actorCompany);
    for (var key : List.of("supplier_company_id", "distributor_company_id", "carrier_company_id"))
      if (c.get(key) != null) companies.add((UUID) c.get(key));
    for (var id : companies) jdbc.queryForList("select id from companies where id=? for share", id);
    var owners =
        jdbc.queryForList(
            "select owner_company_id from workspaces where id=? and status='ACTIVE' for share",
            c.get("workspace_id"));
    if (owners.isEmpty()) throw new BusinessRuleException("Workspace is inactive.");
    if (!Objects.equals(owners.getFirst().get("owner_company_id"), c.get("distributor_company_id")))
      throw new ConflictException("Workspace owner changed; retry.");
    jdbc.queryForList("select id from supply_orders where id=? for update", c.get("order_id"));
    jdbc.queryForList("select id from batches where id=? for update", c.get("id"));
  }

  public List<Map<String, Object>> cycle(UUID id) {
    return id == null
        ? List.of()
        : jdbc.queryForList(
            "select name,production_type,started_on,ended_on from production_cycles where id=?",
            id);
  }

  public List<Map<String, Object>> journals(UUID cycle) {
    return cycle == null
        ? List.of()
        : jdbc.queryForList(
            "select a.name,r.occurred_at,r.data,v.field_schema from production_journal_revisions r"
                + " join production_journals j on j.id=r.journal_id join activity_type_versions v"
                + " on v.id=r.activity_type_version_id join activity_types a on"
                + " a.id=v.activity_type_id where j.production_cycle_id=? and r.is_published=true"
                + " and r.status='APPROVED' order by r.occurred_at,r.id",
            cycle);
  }

  public List<Map<String, Object>> certificates(UUID batch) {
    return jdbc.queryForList(
        "select c.id"
            + " certificate_id,c.company_id,c.scope,c.status,r.name,r.number,r.issuer,r.scope_description,r.valid_from,r.valid_until"
            + " from batch_certificates bc join certificate_revisions r on"
            + " r.id=bc.certificate_revision_id join certificates c on c.id=r.certificate_id where"
            + " bc.batch_id=? order by r.name,c.id",
        batch);
  }

  public List<Map<String, Object>> companyCertificates(UUID companyId, String scope) {
    return jdbc.queryForList(
        "select c.id"
            + " certificate_id,c.company_id,c.scope,c.status,r.name,r.number,r.issuer,r.scope_description,r.valid_from,r.valid_until"
            + " from certificates c join certificate_revisions r on r.certificate_id=c.id where"
            + " c.company_id=? and c.scope=? and r.is_published=true and r.review_status='APPROVED'"
            + " and c.status='ACTIVE' and r.valid_from <= (clock_timestamp() at time zone"
            + " 'Asia/Ho_Chi_Minh')::date and (r.valid_until is null or r.valid_until >="
            + " (clock_timestamp() at time zone 'Asia/Ho_Chi_Minh')::date) order by r.name,c.id",
        companyId,
        scope);
  }

  public List<Map<String, Object>> milestones(Map<String, Object> c) {
    return jdbc.queryForList(
"""
select e.event_type,e.area_name_snapshot,e.occurred_at from trip_events e where e.trip_id=? and e.event_type in ('DEPARTED','PROVINCE_ENTERED','STOP_ARRIVED') and e.occurred_at between ? and ? and (e.event_type<>'STOP_ARRIVED' or e.stop_id=?) order by e.occurred_at,e.recorded_at,e.id
""",
        c.get("trip_id"),
        c.get("loaded_at"),
        c.get("received_at"),
        c.get("stop_id"));
  }

  public Optional<UUID> batchCertificateFileId(UUID batchId, UUID certificateId, UUID companyId) {
    return jdbc
        .queryForList(
            "select r.file_id from batch_certificates bc"
                + " join certificate_revisions r on r.id=bc.certificate_revision_id"
                + " join certificates c on c.id=r.certificate_id"
                + " where bc.batch_id=? and c.id=? and c.company_id=? limit 1",
            UUID.class,
            batchId,
            certificateId,
            companyId)
        .stream()
        .findFirst();
  }

  public Optional<UUID> approvedCertificateFileId(UUID certificateId, UUID companyId) {
    return jdbc
        .queryForList(
            "select r.file_id from certificate_revisions r join certificates c on"
                + " c.id=r.certificate_id where c.id=? and c.company_id=? and"
                + " r.review_status='APPROVED' order by r.is_published desc,r.revision_number desc"
                + " limit 1",
            UUID.class,
            certificateId,
            companyId)
        .stream()
        .findFirst();
  }

  public record Gate(UUID id, UUID batchId, int revision, Instant publishedAt) {}

  public Optional<Gate> gate(String token) {
    return jdbc
        .query(
            "select id,batch_id,revision_number,published_at from trace_publications where"
                + " public_token=? and status='PUBLISHED'",
            (r, n) ->
                new Gate(
                    r.getObject("id", UUID.class),
                    r.getObject("batch_id", UUID.class),
                    r.getInt("revision_number"),
                    r.getTimestamp("published_at").toInstant()),
            token)
        .stream()
        .findFirst();
  }

  public Optional<UUID> productImageFileId(UUID batchId) {
    return jdbc
        .queryForList(
            "select coalesce(wp.image_file_id, sp.image_file_id)"
                + " from batches b"
                + " join supply_orders o on o.id=b.order_id"
                + " join workspace_products wp on wp.id=o.workspace_product_id"
                + " join supplier_products sp on sp.id=b.supplier_product_id"
                + " where b.id=?",
            UUID.class,
            batchId)
        .stream()
        .filter(Objects::nonNull)
        .findFirst();
  }

  public record Live(String history, Names names) {}

  public Live live(UUID id) {
    return jdbc.queryForObject(
"""
select p.history_snapshot,s.name supplier_name,c.name carrier_name,d.name distributor_name,w.name workspace_name,sp.name supplier_product_name,wp.name workspace_product_name,(coalesce(wp.image_file_id,sp.image_file_id) is not null) has_product_image
from trace_publications p join batches b on b.id=p.batch_id join supply_orders o on o.id=b.order_id join goods_receipts gr on gr.batch_id=b.id join trip_batches tb on tb.id=gr.trip_batch_id join trips t on t.id=tb.trip_id
join companies s on s.id=b.supplier_company_id left join companies c on c.id=t.carrier_company_id join workspaces w on w.id=o.workspace_id join companies d on d.id=w.owner_company_id join supplier_products sp on sp.id=b.supplier_product_id join workspace_products wp on wp.id=o.workspace_product_id where p.id=?
""",
        (r, n) ->
            new Live(
                r.getString("history_snapshot"),
                new Names(
                    r.getString("supplier_name"),
                    r.getString("carrier_name"),
                    r.getString("distributor_name"),
                    r.getString("workspace_name"),
                    r.getString("supplier_product_name"),
                    r.getString("workspace_product_name"),
                    r.getBoolean("has_product_image"))),
        id);
  }

  public Set<UUID> revoked(Collection<UUID> ids) {
    return ids.isEmpty()
        ? Set.of()
        : new HashSet<>(
            named.queryForList(
                "select id from certificates where id in (:ids) and status='REVOKED'",
                Map.of("ids", ids),
                UUID.class));
  }

  public static Instant instant(Object value) {
    return value == null
        ? null
        : value instanceof java.sql.Timestamp t
            ? t.toInstant()
            : ((OffsetDateTime) value).toInstant();
  }

  public static LocalDate date(Object value) {
    return value == null ? null : ((java.sql.Date) value).toLocalDate();
  }
}
