package com.supplytrace.modules.procurement.application;

import com.supplytrace.modules.access.application.AuthorizationService;
import com.supplytrace.modules.catalog.application.CatalogQueryService;
import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.procurement.api.ProcurementDtos.*;
import com.supplytrace.modules.procurement.domain.*;
import com.supplytrace.modules.procurement.infrastructure.*;
import com.supplytrace.shared.audit.AuditLogService;
import com.supplytrace.shared.exception.*;
import com.supplytrace.shared.outbox.OutboxService;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.Pageables;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SupplyBiddingService {
  private final SupplyOrderAccessService access;
  private final SupplyOrderRepository orders;
  private final SupplyBidRepository bids;
  private final SupplyBidRevisionRepository revisions;
  private final ProcurementOperationsRepository operations;
  private final CatalogQueryService catalog;
  private final AuthorizationService authz;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final OutboxService outbox;
  private final SupplySchedulePolicy schedule;
  private final SupplyOrderViewMapper views;

  @Transactional
  public BidView submit(UUID workspace, UUID order, BidInput in) {
    var o = access.lock(workspace, order);
    open(o);
    UUID company = authz.company().companyId();
    if (company.equals(operations.activeWorkspace(workspace)))
      throw new BusinessRuleException(
          "Workspace owner must use direct internal supply, not bidding.");
    catalog.requireSupplyEligibility(
        workspace, company, in.supplierProductId(), o.getWorkspaceProductId());
    Instant now = open(o);
    var bid =
        bids.findByOrderIdAndSupplierCompanyId(order, company)
            .orElseGet(() -> new SupplyBid(order, company, in.supplierProductId(), now));
    if (!bid.getSupplierProductId().equals(in.supplierProductId()))
      throw new BusinessRuleException(
          "A bid keeps its original supplier product across revisions.");
    var previous = revisions.findByBidIdAndCurrentTrue(bid.getId());
    int next = previous.map(r -> r.getRevisionNumber() + 1).orElse(1);
    previous.ifPresent(SupplyBidRevision::supersede);
    revisions.flush();
    bid.submit();
    bids.saveAndFlush(bid);
    revisions.saveAndFlush(
        new SupplyBidRevision(bid.getId(), next, in.unitPrice(), actors.current().userId(), now));
    record(o, "SUPPLY_BID_SUBMITTED", bid.getId());
    return view(bid, revisions.findByBidIdOrderByRevisionNumberAsc(bid.getId()));
  }

  @Transactional
  public BidView withdraw(UUID workspace, UUID order) {
    var o = access.lock(workspace, order);
    Instant now = open(o);
    var b =
        bids.findByOrderIdAndSupplierCompanyId(order, authz.company().companyId())
            .orElseThrow(() -> new ResourceNotFoundException("Your bid was not found."));
    if (!b.getStatus().equals("SUBMITTED"))
      throw new ConflictException("Only a submitted bid can be withdrawn.");
    b.withdraw(now);
    record(o, "SUPPLY_BID_WITHDRAWN", b.getId());
    return view(b, revisions.findByBidIdOrderByRevisionNumberAsc(b.getId()));
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<BidView> list(UUID workspace, UUID order, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    access.readVisible(workspace, order);
    boolean buyer = authz.canWorkspace(workspace, "WORKSPACE:order.manage");
    var rows = bids.visible(order, authz.company().companyId(), buyer, page);
    var history =
        rows.isEmpty()
            ? Map.<UUID, List<SupplyBidRevision>>of()
            : revisions
                .findByBidIdInOrderByRevisionNumberAsc(
                    rows.getContent().stream().map(SupplyBid::getId).toList())
                .stream()
                .collect(Collectors.groupingBy(SupplyBidRevision::getBidId));
    return PageResponse.from(rows.map(b -> view(b, history.getOrDefault(b.getId(), List.of()))));
  }

  @Transactional
  public OrderView close(UUID workspace, UUID order) {
    var o = access.lock(workspace, order);
    if (!o.getStatus().equals("OPEN_FOR_BIDDING"))
      throw new ConflictException("Only open bidding can close.");
    Instant now = operations.now();
    o.close(now.isBefore(o.getBidDeadline()) ? now : o.getBidDeadline());
    record(o, "SUPPLY_BIDDING_CLOSED", order);
    orders.flush();
    return views.from(o);
  }

  @Transactional
  public OrderView reopen(UUID workspace, UUID order, Deadline in) {
    var o = access.lock(workspace, order);
    Instant now = operations.now();
    boolean expired =
        o.getStatus().equals("OPEN_FOR_BIDDING")
            && o.getBidDeadline() != null
            && !now.isBefore(o.getBidDeadline());
    if (!o.getStatus().equals("BIDDING_CLOSED") && !expired)
      throw new ConflictException("Only closed or naturally expired unawarded bidding can reopen.");
    schedule.open(
        "BIDDING",
        in.bidDeadline(),
        in.deliveryDeadline() == null ? o.getDeliveryDeadline() : in.deliveryDeadline(),
        now);
    o.rescheduleDelivery(in.deliveryDeadline());
    o.reopen("OPEN_FOR_BIDDING", in.bidDeadline(), now);
    record(o, "SUPPLY_BIDDING_REOPENED", order);
    orders.flush();
    return views.from(o);
  }

  private Instant open(SupplyOrder o) {
    Instant now = operations.now();
    if (!o.getStatus().equals("OPEN_FOR_BIDDING")
        || o.getBidDeadline() == null
        || !now.isBefore(o.getBidDeadline()))
      throw new BusinessRuleException("Bidding is closed or the database deadline has passed.");
    return now;
  }

  private BidView view(SupplyBid b, List<SupplyBidRevision> history) {
    return new BidView(
        b.getId(),
        b.getSupplierCompanyId(),
        b.getSupplierProductId(),
        b.getStatus(),
        history.stream()
            .map(
                r ->
                    new BidRevisionView(
                        r.getId(),
                        r.getRevisionNumber(),
                        r.getUnitPrice(),
                        r.isCurrent(),
                        r.getSubmittedBy(),
                        r.getSubmittedAt()))
            .toList());
  }

  private void record(SupplyOrder o, String event, UUID bid) {
    audit.record(
        actors.current().userId(),
        authz.company().companyId(),
        o.getWorkspaceId(),
        event,
        "SUPPLY_ORDER",
        o.getId(),
        Map.of("bidId", bid));
    outbox.enqueue(
        "SUPPLY_ORDER",
        o.getId(),
        "domain.events",
        event,
        Map.of("workspaceId", o.getWorkspaceId(), "orderId", o.getId(), "bidId", bid));
  }
}
