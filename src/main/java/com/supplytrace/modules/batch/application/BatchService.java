package com.supplytrace.modules.batch.application;

import com.supplytrace.modules.batch.api.BatchDtos.*;
import com.supplytrace.modules.batch.domain.Batch;
import com.supplytrace.modules.batch.infrastructure.*;
import com.supplytrace.modules.catalog.application.CatalogService;
import com.supplytrace.modules.certification.application.CertificationBatchQueryService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.procurement.application.SupplyOrderAccessService;
import com.supplytrace.modules.production.application.ProductionBatchQueryService;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import com.supplytrace.shared.persistence.SearchQuery;
import com.supplytrace.shared.persistence.SearchQueryRepository;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import com.supplytrace.shared.web.SearchFilters;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BatchService {
  private final SearchQueryRepository searches;
  private final BatchRepository batches;
  private final BatchOperationsRepository operations;
  private final SupplyOrderAccessService orders;
  private final ProductionBatchQueryService production;
  private final CertificationBatchQueryService certification;
  private final CatalogService catalog;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final OutboxService outbox;

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<View> list(UUID company, SearchFilters.Batch filter, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    String q = Pageables.normalizeSearch(filter.q());
    boolean textSearch = q != null && !Pageables.isUuid(q);
    String from = " from batches b";
    if (textSearch) from += " join supplier_products p on p.id=b.supplier_product_id";
    var spec =
        new SearchQuery(from, "b", "b.created_at desc,b.id desc")
            .and("b.supplier_company_id=:scope", "scope", company)
            .search(
                q,
                "b.id",
                textSearch ? new String[] {"b.code", "p.code", "p.name"} : new String[] {"b.code"})
            .statuses(
                "b.status",
                filter.status(),
                "PREPARING",
                "READY",
                "ALLOCATED",
                "IN_TRANSIT",
                "RECEIVED",
                "REJECTED_ON_DELIVERY",
                "CANCELLED");
    return page(searches.page(Batch.class, spec, page));
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<View> workspace(UUID workspace, SearchFilters.Batch filter, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    String q = Pageables.normalizeSearch(filter.q());
    boolean textSearch = q != null && !Pageables.isUuid(q);
    String from = " from batches b join supply_orders o on o.id=b.order_id";
    if (textSearch)
      from +=
          " join supplier_products p on p.id=b.supplier_product_id"
              + " join companies c on c.id=b.supplier_company_id";
    var spec =
        new SearchQuery(from, "b", "b.created_at desc,b.id desc")
            .and("o.workspace_id=:scope", "scope", workspace)
            .search(
                q,
                "b.id",
                textSearch
                    ? new String[] {"b.code", "p.code", "p.name", "c.name"}
                    : new String[] {"b.code"})
            .statuses(
                "b.status",
                filter.status(),
                "PREPARING",
                "READY",
                "ALLOCATED",
                "IN_TRANSIT",
                "RECEIVED",
                "REJECTED_ON_DELIVERY",
                "CANCELLED");
    return page(searches.page(Batch.class, spec, page));
  }

  @Transactional(readOnly = true)
  public View workspaceDetail(UUID workspace, UUID id) {
    return view(batches.inWorkspace(id, workspace).orElseThrow(this::missing));
  }

  private PageResponse<View> page(Page<Batch> rows) {
    var content = rows.getContent();
    var links = operations.certificatesByBatches(content.stream().map(Batch::getId).toList());
    var shipping =
        operations.shippingResponsibilitiesByOrders(
            content.stream().map(Batch::getOrderId).distinct().toList());
    return PageResponse.from(
        rows.map(
            b -> view(b, links.getOrDefault(b.getId(), List.of()), shipping.get(b.getOrderId()))));
  }

  @Transactional(readOnly = true)
  public View get(UUID company, UUID id) {
    return view(batches.findByIdAndSupplierCompanyId(id, company).orElseThrow(this::missing));
  }

  @Transactional
  public View prepare(UUID company, UUID id, Preparation in) {
    if (in.productionCycleId() == null && in.preparedQuantity() == null)
      throw new BusinessRuleException("Provide a production cycle or prepared quantity.");
    var locked = lock(company, id);
    var b = locked.batch();
    state(b, "PREPARING");
    if (in.productionCycleId() != null)
      production.requireUsableCycle(in.productionCycleId(), company, b.getSupplierProductId());
    if (in.preparedQuantity() != null)
      catalog.validateQuantityForUnit(b.getUnitId(), in.preparedQuantity());
    b.prepare(in.productionCycleId(), in.preparedQuantity());
    batches.flush();
    record(locked, "BATCH_PREPARATION_UPDATED");
    return view(b);
  }

  @Transactional
  public View certificates(UUID company, UUID id, Certificates in) {
    var locked = lock(company, id);
    var b = locked.batch();
    if (!Set.of("PREPARING", "READY").contains(b.getStatus()))
      throw new ConflictException("Certificates can change only before batch allocation.");
    if (operations.allocated(id))
      throw new BusinessRuleException("Batch is already allocated to a trip.");
    for (UUID revision : new TreeSet<>(in.certificateRevisionIds()))
      certification.requireEligibleRevision(revision, company);
    operations.replaceCertificates(id, in.certificateRevisionIds(), actors.current().userId());
    record(locked, "BATCH_CERTIFICATES_UPDATED");
    return view(b);
  }

  @Transactional
  public View ready(UUID company, UUID id) {
    var locked = lock(company, id);
    var b = locked.batch();
    state(b, "PREPARING");
    BigDecimal requested = locked.order().requestedQuantity();
    BigDecimal maxAllowed = requested.multiply(new BigDecimal("1.1"));
    if (b.getProductionCycleId() == null
        || b.getPreparedQuantity() == null
        || b.getPreparedQuantity().compareTo(requested) < 0
        || b.getPreparedQuantity().compareTo(maxAllowed) > 0)
      throw new BusinessRuleException(
          "Production cycle and prepared quantity within 100%..110% of requested quantity are"
              + " required before READY.");
    production.requireUsableCycle(b.getProductionCycleId(), company, b.getSupplierProductId());
    catalog.validateQuantityForUnit(b.getUnitId(), b.getPreparedQuantity());
    for (UUID revision : operations.certificates(id))
      certification.requireEligibleRevision(revision, company);
    b.ready(orders.databaseNow());
    batches.flush();
    record(locked, "BATCH_READY");
    return view(b);
  }

  private Locked lock(UUID company, UUID id) {
    UUID order = batches.scopedOrderId(id, company).orElseThrow(this::missing);
    var parent = orders.lockForBatch(order);
    var b =
        batches
            .lock(id)
            .filter(x -> x.getSupplierCompanyId().equals(company))
            .orElseThrow(this::missing);
    return new Locked(b, parent);
  }

  private View view(Batch b) {
    return view(
        b, operations.certificates(b.getId()), operations.shippingResponsibility(b.getOrderId()));
  }

  private View view(Batch b, List<UUID> certificates, String shippingResponsibility) {
    return new View(
        b.getId(),
        b.getOrderId(),
        b.getAwardId(),
        b.getSupplierCompanyId(),
        b.getSupplierProductId(),
        b.getProductionCycleId(),
        b.getCode(),
        b.getPreparedQuantity(),
        b.getUnitId(),
        b.getStatus(),
        b.getReadyAt(),
        b.getCancelledAt(),
        b.getVersion(),
        certificates,
        shippingResponsibility);
  }

  private void state(Batch b, String status) {
    if (!b.getStatus().equals(status)) throw new ConflictException("Batch must be " + status + ".");
  }

  private ResourceNotFoundException missing() {
    return new ResourceNotFoundException("Batch was not found in this supplier company.");
  }

  private void record(Locked l, String event) {
    var b = l.batch();
    audit.record(
        actors.current().userId(),
        b.getSupplierCompanyId(),
        l.order().workspaceId(),
        event,
        "BATCH",
        b.getId(),
        Map.of());
    outbox.enqueue(
        "BATCH",
        b.getId(),
        "domain.events",
        event,
        Map.of(
            "batchId",
            b.getId(),
            "orderId",
            b.getOrderId(),
            "workspaceId",
            l.order().workspaceId()));
  }

  private record Locked(Batch batch, SupplyOrderAccessService.BatchOrder order) {}
}
