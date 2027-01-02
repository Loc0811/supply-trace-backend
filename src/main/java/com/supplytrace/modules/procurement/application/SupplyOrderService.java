package com.supplytrace.modules.procurement.application;

import com.supplytrace.modules.access.application.AuthorizationService;
import com.supplytrace.modules.catalog.application.*;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.procurement.api.ProcurementDtos.*;
import com.supplytrace.modules.procurement.domain.SupplyOrder;
import com.supplytrace.modules.procurement.infrastructure.*;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import com.supplytrace.shared.persistence.SearchQuery;
import com.supplytrace.shared.persistence.SearchQueryRepository;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import com.supplytrace.shared.web.SearchFilters;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class SupplyOrderService {
  private final SearchQueryRepository searches;
  private final SupplyAwardService awards;
  private final SupplyOrderRepository orders;
  private final SupplyOrderAccessService access;
  private final ProcurementOperationsRepository operations;
  private final CatalogQueryService catalog;
  private final CatalogService units;
  private final AuthorizationService authz;
  private final CurrentActorProvider actors;
  private final ObjectMapper json;
  private final AuditLogService audit;
  private final OutboxService outbox;
  private final SupplySchedulePolicy schedule;
  private final SupplyOrderViewMapper views;

  @Transactional
  public OrderView create(UUID workspace, Create in) {
    operations.lockCompany(authz.company().companyId());
    operations.activeWorkspace(workspace);
    var product = catalog.productForOrder(workspace, in.workspaceProductId());
    UUID unit = (UUID) product.get("unit_id");
    units.validateQuantityForUnit(unit, in.requestedQuantity());
    Instant now = operations.now();
    schedule.open(in.selectionMethod(), in.bidDeadline(), in.deliveryDeadline(), now);
    String code =
        in.code() == null
            ? "SO-" + UUID.randomUUID().toString().replace("-", "")
            : in.code().trim().toUpperCase(Locale.ROOT);
    if (code.isBlank()) throw new BusinessRuleException("Order code must not be blank.");
    var o =
        orders.saveAndFlush(
            new SupplyOrder(
                workspace,
                in.workspaceProductId(),
                code,
                in.selectionMethod(),
                in.shippingResponsibility(),
                in.requestedQuantity(),
                unit,
                in.bidDeadline(),
                in.deliveryDeadline(),
                actors.current().userId(),
                now));
    record(o, "SUPPLY_ORDER_CREATED");
    return views.from(o);
  }

  @Transactional
  public OrderView update(UUID workspace, UUID id, Update in) {
    var o = access.lock(workspace, id);
    state(o, "DRAFT");
    var product =
        catalog.productForOrder(
            workspace,
            in.workspaceProductId() == null ? o.getWorkspaceProductId() : in.workspaceProductId());
    UUID unit = (UUID) product.get("unit_id");
    String method = in.selectionMethod() == null ? o.getSelectionMethod() : in.selectionMethod();
    Instant bid = in.bidDeadline() == null ? o.getBidDeadline() : in.bidDeadline();
    schedule.open(
        method,
        bid,
        in.deliveryDeadline() == null ? o.getDeliveryDeadline() : in.deliveryDeadline(),
        operations.now());
    units.validateQuantityForUnit(
        unit, in.requestedQuantity() == null ? o.getRequestedQuantity() : in.requestedQuantity());
    o.draft(
        in.workspaceProductId(),
        in.selectionMethod(),
        in.shippingResponsibility(),
        in.requestedQuantity(),
        unit,
        in.bidDeadline(),
        in.deliveryDeadline());
    orders.flush();
    record(o, "SUPPLY_ORDER_UPDATED");
    return views.from(o);
  }

  @Transactional
  public OrderView publish(UUID workspace, UUID id) {
    var o = access.lock(workspace, id);
    state(o, "DRAFT");
    var p = catalog.productForOrder(workspace, o.getWorkspaceProductId());
    Instant now = operations.now();
    schedule.open(o.getSelectionMethod(), o.getBidDeadline(), o.getDeliveryDeadline(), now);
    UUID unit = (UUID) p.get("unit_id");
    units.validateQuantityForUnit(unit, o.getRequestedQuantity());
    var snapshot =
        Map.of(
            "code",
            p.get("code"),
            "name",
            p.get("name"),
            "specification",
            json.readTree((String) p.get("specification")),
            "unitCode",
            p.get("unit_code"));
    o.publish(unit, json.writeValueAsString(snapshot), now);
    orders.flush();
    record(o, "SUPPLY_ORDER_PUBLISHED");
    return views.from(o);
  }

  @Transactional
  public OrderView switchToBidding(UUID workspace, UUID id, Deadline in) {
    var o = access.lock(workspace, id);
    state(o, "OPEN_DIRECT");
    Instant now = operations.now();
    operations.expireInvitations(id, now);
    if (operations.pendingInvitation(id))
      throw new ConflictException("Cancel or resolve the pending invitation first.");
    schedule.open(
        "BIDDING",
        in.bidDeadline(),
        in.deliveryDeadline() == null ? o.getDeliveryDeadline() : in.deliveryDeadline(),
        now);
    o.rescheduleDelivery(in.deliveryDeadline());
    o.reopen("OPEN_FOR_BIDDING", in.bidDeadline(), now);
    orders.flush();
    record(o, "SUPPLY_ORDER_BIDDING_OPENED");
    return views.from(o);
  }

  @Transactional
  public OrderView cancel(UUID workspace, UUID id) {
    var o = access.lock(workspace, id);
    if (Set.of("COMPLETED", "CANCELLED").contains(o.getStatus()))
      throw new ConflictException("Order cannot be cancelled in this state.");
    awards.cancelActiveAward(o);
    operations.cancelSelections(id);
    o.cancel();
    orders.flush();
    record(o, "SUPPLY_ORDER_CANCELLED");
    return views.from(o);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<OrderView> list(UUID workspace, SearchFilters.Order filter, Pageable page) {
    Pageables.allowed(
        filter.sortBy(),
        "sortBy",
        "created_desc",
        "delivery_deadline_asc",
        "delivery_deadline_desc");
    Pageables.range(filter.deliveryDeadlineFrom(), filter.deliveryDeadlineTo());
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    boolean buyer = authz.canWorkspace(workspace, "WORKSPACE:order.manage");
    String order =
        switch (filter.sortBy() == null ? "created_desc" : filter.sortBy()) {
          case "delivery_deadline_asc" -> "o.delivery_deadline asc nulls last,o.id desc";
          case "delivery_deadline_desc" -> "o.delivery_deadline desc nulls last,o.id desc";
          default -> "o.created_at desc,o.id desc";
        };
    var spec =
        new SearchQuery(
                """
from supply_orders o
""",
                "o",
                order)
            .and(
                """
o.workspace_id=:workspace and (:buyer or (o.status<>'DRAFT' and (
(o.status in ('OPEN_FOR_BIDDING','BIDDING_CLOSED') and exists(select 1 from product_mappings m join supplier_products p on p.id=m.supplier_product_id where m.workspace_product_id=o.workspace_product_id and m.status='APPROVED' and p.company_id=:company and p.status='ACTIVE'))
or exists(select 1 from supply_bids b where b.order_id=o.id and b.supplier_company_id=:company)
or exists(select 1 from supply_invitations i where i.order_id=o.id and i.supplier_company_id=:company)
or exists(select 1 from supply_awards a where a.order_id=o.id and a.supplier_company_id=:company))))
""")
            .and("o.workspace_id=:workspace", "workspace", workspace)
            .search(
                filter.q(),
                null,
                "o.code",
                "o.product_snapshot->>'code'",
                "o.product_snapshot->>'name'")
            .equal(
                "o.status",
                filter.status(),
                "DRAFT",
                "OPEN_DIRECT",
                "OPEN_FOR_BIDDING",
                "BIDDING_CLOSED",
                "AWARDED",
                "COMPLETED",
                "CANCELLED")
            .equal("o.selection_method", filter.selectionMethod(), "DIRECT", "BIDDING")
            .equal(
                "o.shipping_responsibility",
                filter.shippingResponsibility(),
                "SUPPLIER_ARRANGED",
                "BUYER_PICKUP");
    spec.param("buyer", buyer).param("company", authz.company().companyId());
    if (filter.deliveryDeadlineFrom() != null)
      spec.and("o.delivery_deadline>=:deadlineFrom", "deadlineFrom", filter.deliveryDeadlineFrom());
    if (filter.deliveryDeadlineTo() != null)
      spec.and("o.delivery_deadline<=:deadlineTo", "deadlineTo", filter.deliveryDeadlineTo());
    return PageResponse.from(searches.page(SupplyOrder.class, spec, page).map(views::from));
  }

  @Transactional(readOnly = true)
  public OrderView get(UUID workspace, UUID id) {
    return views.from(access.readVisible(workspace, id));
  }

  private void state(SupplyOrder o, String status) {
    if (!o.getStatus().equals(status)) throw new ConflictException("Order must be " + status + ".");
  }

  private void record(SupplyOrder o, String action) {
    audit.record(
        actors.current().userId(),
        authz.company().companyId(),
        o.getWorkspaceId(),
        action,
        "SUPPLY_ORDER",
        o.getId(),
        Map.of());
    outbox.enqueue(
        "SUPPLY_ORDER",
        o.getId(),
        "domain.events",
        action,
        Map.of(
            "workspaceId",
            o.getWorkspaceId(),
            "orderId",
            o.getId(),
            "selectionMethod",
            o.getSelectionMethod(),
            "workspaceProductId",
            o.getWorkspaceProductId()));
  }
}
