package com.supplytrace.modules.receiving.application;

import com.supplytrace.modules.catalog.application.CatalogService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.receiving.api.ReceivingDtos.*;
import com.supplytrace.modules.receiving.domain.*;
import com.supplytrace.modules.receiving.infrastructure.*;
import com.supplytrace.modules.storage.application.StorageService;
import com.supplytrace.modules.transport.application.TransportReceivingService;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import com.supplytrace.shared.persistence.SearchQuery;
import com.supplytrace.shared.persistence.SearchQueryRepository;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReceivingService {
  private final SearchQueryRepository searches;
  private final GoodsReceiptRepository receipts;
  private final InventoryEntryRepository inventory;
  private final ReceivingOperations operations;
  private final TransportReceivingService transport;
  private final StorageService storage;
  private final CatalogService catalog;
  private final CurrentActorProvider actors;
  private final com.supplytrace.modules.access.application.AuthorizationService authz;
  private final AuditLogService audit;
  private final OutboxService outbox;

  @Transactional
  public ReceiptView confirm(UUID workspace, UUID batch, Confirm in) {
    if (in.podFileIds() == null || in.podFileIds().isEmpty())
      throw new BusinessRuleException("At least one recipient-owned POD image is required.");
    var c = transport.lock(workspace, batch);
    if (receipts.existsByBatchId(batch))
      throw new ConflictException("Batch has already been received.");
    UUID actorCompany = authz.company().companyId();
    for (UUID file : new TreeSet<>(in.podFileIds()))
      try {
        storage.requireAvailableFile(file, actorCompany, "image/");
      } catch (ResourceNotFoundException | BusinessRuleException ex) {
        throw new BusinessRuleException(
            "Every POD file must be an available recipient-owned image.");
      }
    catalog.validateRecordedQuantityForUnit(c.unitId(), in.receivedQuantity());
    if (in.receivedQuantity().compareTo(c.expectedQuantity()) > 0)
      throw new BusinessRuleException("Received quantity cannot exceed prepared quantity.");
    var now = transport.now();
    var r =
        receipts.saveAndFlush(
            new GoodsReceipt(
                batch,
                c.cargoId(),
                workspace,
                c.expectedQuantity(),
                in.receivedQuantity(),
                c.unitId(),
                actors.current().userId(),
                now,
                in.note()));
    operations.attach(r.getId(), in.podFileIds());
    if (in.receivedQuantity().signum() > 0)
      inventory.saveAndFlush(
          new InventoryEntry(
              workspace,
              c.workspaceProductId(),
              batch,
              r.getId(),
              in.receivedQuantity(),
              c.unitId(),
              now));
    transport.finish(c, in.receivedQuantity());
    audit.record(
        actors.current().userId(),
        actorCompany,
        workspace,
        "GOODS_RECEIVED",
        "GOODS_RECEIPT",
        r.getId(),
        Map.of("batchId", batch, "receivedQuantity", in.receivedQuantity()));
    outbox.enqueue(
        "GOODS_RECEIPT",
        r.getId(),
        "domain.events",
        "GOODS_RECEIVED",
        Map.of(
            "receiptId",
            r.getId(),
            "batchId",
            batch,
            "workspaceId",
            workspace,
            "tripId",
            c.tripId()));
    return view(r, operations.files(r.getId()));
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<ReceiptView> list(UUID workspace, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("receivedAt"), Sort.Order.desc("id")));
    var rows = receipts.findByWorkspaceId(workspace, page);
    var links = operations.files(rows.getContent().stream().map(GoodsReceipt::getId).toList());
    return PageResponse.from(rows.map(r -> view(r, links.getOrDefault(r.getId(), List.of()))));
  }

  @Transactional(readOnly = true)
  public ReceiptView get(UUID workspace, UUID id) {
    var r =
        receipts
            .findByIdAndWorkspaceId(id, workspace)
            .orElseThrow(
                () -> new ResourceNotFoundException("Receipt was not found in this workspace."));
    return view(r, operations.files(id));
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<EntryView> entries(UUID workspace, UUID workspaceProductId, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("recordedAt"), Sort.Order.desc("id")));
    var spec =
        new SearchQuery(" from inventory_entries x", "x", "x.recorded_at desc,x.id desc")
            .and("x.workspace_id=:workspace", "workspace", workspace);
    if (workspaceProductId != null)
      spec.and("x.workspace_product_id=:product", "product", workspaceProductId);

    return PageResponse.from(
        searches
            .page(InventoryEntry.class, spec, page)
            .map(
                e ->
                    new EntryView(
                        e.getId(),
                        e.getWorkspaceProductId(),
                        e.getBatchId(),
                        e.getReceiptId(),
                        e.getQuantity(),
                        e.getUnitId(),
                        e.getRecordedAt())));
  }

  @Transactional(readOnly = true, timeout = 5)
  public Map<String, Object> summary(UUID workspace) {
    return Map.of("label", "Tổng lượng đã nhập kho", "groups", operations.summary(workspace));
  }

  private ReceiptView view(GoodsReceipt r, List<UUID> files) {
    return new ReceiptView(
        r.getId(),
        r.getBatchId(),
        r.getTripBatchId(),
        r.getWorkspaceId(),
        r.getExpectedQuantity(),
        r.getReceivedQuantity(),
        r.getExpectedQuantity().subtract(r.getReceivedQuantity()),
        r.getUnitId(),
        r.getReceivedBy(),
        r.getReceivedAt(),
        r.getNote(),
        files);
  }
}
