package com.supplytrace.modules.procurement.application;

import com.supplytrace.modules.access.application.AuthorizationService;
import com.supplytrace.modules.batch.application.BatchCreationService;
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
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
@RequiredArgsConstructor
public class SupplyAwardService {
  private final SupplyOrderAccessService access;
  private final SupplyOrderRepository orders;
  private final SupplyAwardRepository awards;
  private final SupplyBidRepository bids;
  private final SupplyBidRevisionRepository revisions;
  private final ProcurementOperationsRepository operations;
  private final BatchCreationService batches;
  private final CatalogQueryService catalog;
  private final AuthorizationService authz;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final OutboxService outbox;
  private final SupplySchedulePolicy schedule;

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<AwardView> list(UUID workspace, UUID order, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("selectedAt"), Sort.Order.desc("id")));
    access.readVisible(workspace, order);
    boolean buyer = authz.canWorkspace(workspace, "WORKSPACE:order.manage");
    var rows = awards.visible(order, authz.company().companyId(), buyer, page);
    var ids =
        batches.batchIdsForAwards(rows.getContent().stream().map(SupplyAward::getId).toList());
    return PageResponse.from(rows.map(a -> view(a, ids.get(a.getId()))));
  }

  @Transactional
  public AwardView award(UUID workspace, UUID id, AwardInput in) {
    UUID supplier =
        bids.supplierCompany(in.bidId(), id)
            .orElseThrow(() -> new ResourceNotFoundException("Bid was not found in this order."));
    var o = access.lock(workspace, id, supplier);
    Instant now = operations.now();
    if (o.getStatus().equals("OPEN_FOR_BIDDING")
        && o.getBidDeadline() != null
        && !now.isBefore(o.getBidDeadline())) o.close(o.getBidDeadline());
    if (!o.getStatus().equals("BIDDING_CLOSED"))
      throw new BusinessRuleException(
          "Close bidding or wait until its deadline before selecting a winner.");
    var b =
        bids.findByIdAndOrderId(in.bidId(), id)
            .orElseThrow(() -> new ResourceNotFoundException("Bid was not found in this order."));
    if (!b.getStatus().equals("SUBMITTED"))
      throw new ConflictException("Only submitted bids can win.");
    var r =
        revisions
            .findByBidIdAndCurrentTrue(b.getId())
            .orElseThrow(() -> new BusinessRuleException("Bid has no current revision."));
    catalog.requireSupplyEligibility(
        workspace, b.getSupplierCompanyId(), b.getSupplierProductId(), o.getWorkspaceProductId());
    var result =
        create(
            o,
            b.getSupplierCompanyId(),
            b.getSupplierProductId(),
            b.getId(),
            r.getId(),
            null,
            r.getUnitPrice(),
            operations.now());
    return result;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public AwardView acceptInvitation(SupplyOrder o, SupplyInvitation invitation) {
    Instant now = operations.now();
    if (!o.getStatus().equals("OPEN_DIRECT") || !invitation.getStatus().equals("PENDING"))
      throw new ConflictException("Invitation/order is no longer open.");
    catalog.requireSupplyEligibility(
        o.getWorkspaceId(),
        invitation.getSupplierCompanyId(),
        invitation.getSupplierProductId(),
        o.getWorkspaceProductId());
    now = operations.now();
    if (!now.isBefore(invitation.getExpiresAt()))
      throw new BusinessRuleException("Invitation has expired.");
    invitation.respond("ACCEPTED", now);
    return create(
        o,
        invitation.getSupplierCompanyId(),
        invitation.getSupplierProductId(),
        null,
        null,
        invitation.getId(),
        invitation.getOfferedUnitPrice(),
        now);
  }

  private AwardView create(
      SupplyOrder o,
      UUID company,
      UUID product,
      UUID bid,
      UUID revision,
      UUID invitation,
      BigDecimal price,
      Instant now) {
    if (awards.findByOrderIdAndStatus(o.getId(), "ACTIVE").isPresent())
      throw new ConflictException("Order already has an active award.");
    var a =
        awards.saveAndFlush(
            new SupplyAward(
                o.getId(),
                company,
                product,
                bid,
                revision,
                invitation,
                price,
                actors.current().userId(),
                now));
    o.awarded();
    // Direct selections can follow earlier bidding rounds too; close their remaining submissions.
    for (var candidate : bids.findByOrderId(o.getId())) {
      if (bid != null && candidate.getId().equals(bid)) candidate.select();
      else if (candidate.getStatus().equals("SUBMITTED")) candidate.notSelected();
    }
    bids.flush();
    orders.flush();
    UUID batch = batches.createForAward(o.getId(), a.getId(), company, product, o.getUnitId(), now);
    record(
        o,
        a,
        "SUPPLY_ORDER_AWARDED",
        Map.of(
            "selectedBy",
            a.getSelectedBy(),
            "selectedAt",
            now.toString(),
            "unitPrice",
            price,
            "batchId",
            batch));
    return view(a, batch);
  }

  @Transactional
  public AwardView revoke(UUID workspace, UUID order, UUID award, Revoke in) {
    var o = access.lock(workspace, order);
    if (!o.getStatus().equals("AWARDED"))
      throw new ConflictException("Order must be awarded before revocation.");
    var a =
        awards
            .findByIdAndOrderId(award, order)
            .orElseThrow(() -> new ResourceNotFoundException("Award was not found in this order."));
    if (!a.getStatus().equals("ACTIVE")) throw new ConflictException("Award is no longer active.");
    Instant now = operations.now();
    Instant delivery =
        in.newDeliveryDeadline() == null ? o.getDeliveryDeadline() : in.newDeliveryDeadline();
    if (in.reopenMode().equals("OPEN_FOR_BIDDING"))
      schedule.open("BIDDING", in.newBidDeadline(), delivery, now);
    else
      schedule.delivery(
          in.reopenMode().equals("BIDDING_CLOSED")
              ? (o.getBidDeadline() == null ? now : o.getBidDeadline())
              : null,
          delivery,
          now);
    if (in.reopenMode().equals("BIDDING_CLOSED")
        && bids.findByOrderId(order).stream()
            .noneMatch(
                b ->
                    b.getStatus().equals("NOT_SELECTED")
                        && !b.getSupplierCompanyId().equals(a.getSupplierCompanyId())
                        && !b.getId().equals(a.getBidId())))
      throw new BusinessRuleException(
          "Closed bidding requires another non-selected supplier bid; reopen direct/bidding"
              + " otherwise.");
    UUID batch = revokeLocked(o, a, in.reason().trim(), now);
    o.rescheduleDelivery(in.newDeliveryDeadline());
    o.reopen(in.reopenMode(), in.newBidDeadline(), now);
    orders.flush();
    return view(a, batch);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void cancelActiveAward(SupplyOrder o) {
    var active = awards.findByOrderIdAndStatus(o.getId(), "ACTIVE");
    if (active.isPresent())
      revokeLocked(o, active.get(), "Order cancelled by buyer.", operations.now());
  }

  private UUID revokeLocked(SupplyOrder o, SupplyAward a, String reason, Instant now) {
    UUID batch = batches.cancelForAward(a.getId(), now);
    a.revoke(actors.current().userId(), now, reason);
    awards.flush();
    for (var b : bids.findByOrderId(o.getId())) {
      if (b.getSupplierCompanyId().equals(a.getSupplierCompanyId())) b.withdraw(now);
      else if (b.getStatus().equals("NOT_SELECTED")) b.submit();
    }
    bids.flush();
    record(o, a, "SUPPLY_AWARD_REVOKED", Map.of("reason", reason, "batchId", batch));
    return batch;
  }

  private AwardView view(SupplyAward a, UUID batch) {
    return new AwardView(
        a.getId(),
        a.getOrderId(),
        a.getSupplierCompanyId(),
        a.getSupplierProductId(),
        a.getBidId(),
        a.getBidRevisionId(),
        a.getInvitationId(),
        a.getUnitPrice(),
        a.getStatus(),
        a.getSelectedBy(),
        a.getSelectedAt(),
        batch,
        a.getRevokedBy(),
        a.getRevokedAt(),
        a.getRevocationReason());
  }

  private void record(SupplyOrder o, SupplyAward a, String event, Map<String, ?> details) {
    audit.record(
        actors.current().userId(),
        authz.company().companyId(),
        o.getWorkspaceId(),
        event,
        "SUPPLY_AWARD",
        a.getId(),
        details);
    outbox.enqueue(
        "SUPPLY_ORDER",
        o.getId(),
        "domain.events",
        event,
        Map.of(
            "workspaceId",
            o.getWorkspaceId(),
            "orderId",
            o.getId(),
            "awardId",
            a.getId(),
            "supplierCompanyId",
            a.getSupplierCompanyId()));
  }
}
