package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.api.TripPlanningDtos.*;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TripPlanningRepository {
  private final NamedParameterJdbcTemplate jdbc;

  private static final String SUPPLIERS =
      """
select c.id,c.name from companies c
where c.status='ACTIVE' and exists(
  select 1 from company_bundles cb join permission_bundles pb on pb.id=cb.bundle_id
  where cb.company_id=c.id and cb.disabled_at is null and pb.code='SUPPLY' and pb.status='ACTIVE')
and ((c.id=:company and (:supply or :pickup)) or (:pickup and exists(
  select 1 from batches b join supply_orders o on o.id=b.order_id
  join workspaces w on w.id=o.workspace_id
  join workspace_companies wc on wc.workspace_id=w.id and wc.company_id=c.id
  where b.supplier_company_id=c.id and b.status='READY' and o.status='AWARDED'
  and o.shipping_responsibility='BUYER_PICKUP' and w.owner_company_id=:company
  and w.status='ACTIVE' and wc.status='ACTIVE')))
""";

  public PageResponse<PickupOption> pickups(
      UUID company, boolean supply, boolean pickup, Pageable page) {
    page = Pageables.sanitize(page, Sort.unsorted());
    var args =
        new HashMap<String, Object>(
            Map.of(
                "company",
                company,
                "supply",
                supply,
                "pickup",
                pickup,
                "limit",
                page.getPageSize(),
                "offset",
                page.getOffset()));
    var companies =
        jdbc.queryForList(SUPPLIERS + " order by c.name,c.id limit :limit offset :offset", args);
    var ids = companies.stream().map(c -> (UUID) c.get("id")).toList();
    var locations = locations(ids, false);
    return Pageables.response(
        companies.stream()
            .map(
                c ->
                    new PickupOption(
                        (UUID) c.get("id"),
                        (String) c.get("name"),
                        locations.getOrDefault((UUID) c.get("id"), List.of())))
            .toList(),
        page,
        () -> jdbc.queryForObject("select count(*) from (" + SUPPLIERS + ") q", args, Long.class));
  }

  private static final String WORKSPACES =
      """
select w.id,w.name,w.owner_company_id,c.name owner_name from workspaces w
join companies c on c.id=w.owner_company_id and c.status='ACTIVE'
join workspace_companies wc on wc.workspace_id=w.id and wc.company_id=:supplier and wc.status='ACTIVE'
where w.status='ACTIVE' and exists(select 1 from companies supplier where supplier.id=:supplier
  and supplier.status='ACTIVE' and exists(select 1 from company_bundles cb
    join permission_bundles pb on pb.id=cb.bundle_id where cb.company_id=supplier.id
    and cb.disabled_at is null and pb.code='SUPPLY' and pb.status='ACTIVE'))
and ((:supply and :company=:supplier) or (:pickup and w.owner_company_id=:company))
""";

  public PageResponse<DeliveryOption> deliveries(
      UUID trip, UUID company, UUID supplier, boolean supply, boolean pickup, Pageable page) {
    page = Pageables.sanitize(page, Sort.unsorted());
    var args =
        new HashMap<String, Object>(
            Map.of(
                "company",
                company,
                "supplier",
                supplier,
                "supply",
                supply,
                "pickup",
                pickup,
                "limit",
                page.getPageSize(),
                "offset",
                page.getOffset()));
    var workspaces =
        jdbc.queryForList(WORKSPACES + " order by w.name,w.id limit :limit offset :offset", args);
    var ids = workspaces.stream().map(w -> (UUID) w.get("id")).toList();
    var locations = locations(ids, true);
    var batches = new HashMap<UUID, List<ReadyBatchOption>>();
    if (!ids.isEmpty()) {
      args.put("workspaces", ids);
      args.put("trip", trip);
      jdbc.query(
          """
select o.workspace_id,b.id,b.code,p.code product_code,p.name product_name,
  b.prepared_quantity,u.code unit_code,o.shipping_responsibility
from batches b join supply_orders o on o.id=b.order_id
join supplier_products p on p.id=b.supplier_product_id join units u on u.id=b.unit_id
where o.workspace_id in (:workspaces) and b.supplier_company_id=:supplier
  and b.status='READY' and o.status='AWARDED'
  and ((:supply and :company=:supplier and o.shipping_responsibility='SUPPLIER_ARRANGED')
    or (:pickup and o.shipping_responsibility='BUYER_PICKUP' and exists(
      select 1 from workspaces w where w.id=o.workspace_id and w.owner_company_id=:company)))
  and not exists(select 1 from trip_batches old join batches old_b on old_b.id=old.batch_id
    join supply_orders old_o on old_o.id=old_b.order_id where old.trip_id=:trip
    and old.released_at is null and old_o.shipping_responsibility<>o.shipping_responsibility)
order by b.created_at,b.id
""",
          args,
          rs -> {
            UUID workspace = rs.getObject("workspace_id", UUID.class);
            batches
                .computeIfAbsent(workspace, ignored -> new ArrayList<>())
                .add(
                    new ReadyBatchOption(
                        rs.getObject("id", UUID.class),
                        rs.getString("code"),
                        rs.getString("product_code"),
                        rs.getString("product_name"),
                        rs.getBigDecimal("prepared_quantity"),
                        rs.getString("unit_code"),
                        rs.getString("shipping_responsibility")));
          });
    }
    return Pageables.response(
        workspaces.stream()
            .map(
                w ->
                    new DeliveryOption(
                        (UUID) w.get("id"),
                        (String) w.get("name"),
                        (UUID) w.get("owner_company_id"),
                        (String) w.get("owner_name"),
                        locations.getOrDefault((UUID) w.get("id"), List.of()),
                        batches.getOrDefault((UUID) w.get("id"), List.of())))
            .toList(),
        page,
        () -> jdbc.queryForObject("select count(*) from (" + WORKSPACES + ") q", args, Long.class));
  }

  private Map<UUID, List<LocationOption>> locations(List<UUID> ids, boolean destination) {
    var result = new HashMap<UUID, List<LocationOption>>();
    if (ids.isEmpty()) return result;
    String sql =
        destination
            ? """
            select w.id lookup_id,l.id,l.name,l.address from workspaces w
            join locations l on l.company_id=w.owner_company_id and l.status='ACTIVE'
            and (l.workspace_id is null or l.workspace_id=w.id)
            where w.id in (:ids) order by l.name,l.id
            """
            : "select company_id lookup_id,id,name,address from locations where company_id in"
                + " (:ids) and status='ACTIVE' order by name,id";
    jdbc.query(
        sql,
        Map.of("ids", ids),
        rs -> {
          UUID key = rs.getObject("lookup_id", UUID.class);
          result
              .computeIfAbsent(key, ignored -> new ArrayList<>())
              .add(
                  new LocationOption(
                      rs.getObject("id", UUID.class),
                      rs.getString("name"),
                      rs.getString("address")));
        });
    return result;
  }
}
