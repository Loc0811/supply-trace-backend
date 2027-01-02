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
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SupplyInvitationService {
  private final SupplyOrderAccessService access;
  private final SupplyInvitationRepository invitations;
  private final ProcurementOperationsRepository operations;
  private final SupplyAwardService awards;
  private final CatalogQueryService catalog;
  private final AuthorizationService authz;
  private final CurrentActorProvider actors;
  private final AuditLogService audit;
  private final OutboxService outbox;

  @Transactional
  public InvitationView invite(UUID workspace, UUID order, Invite in) {
    var o = access.lock(workspace, order, in.supplierCompanyId());
    direct(o);
    catalog.requireSupplyEligibility(
        workspace, in.supplierCompanyId(), in.supplierProductId(), o.getWorkspaceProductId());
    Instant now = operations.now();
    if (!in.expiresAt().isAfter(now))
      throw new BusinessRuleException("Invitation expiry must be in the future.");
    operations.expireInvitations(order, now);
    if (operations.pendingInvitation(order))
      throw new ConflictException("Order already has a pending invitation.");
    var i =
        invitations.saveAndFlush(
            new SupplyInvitation(
                order,
                in.supplierCompanyId(),
                in.supplierProductId(),
                in.offeredUnitPrice(),
                in.expiresAt(),
                actors.current().userId(),
                now));
    record(o, i, "SUPPLY_INVITATION_SENT");
    return view(i);
  }

  @Transactional
  public InvitationView cancel(UUID workspace, UUID order, UUID invitation) {
    var o = access.lock(workspace, order);
    var i = find(order, invitation);
    pending(i);
    i.respond("CANCELLED", operations.now());
    record(o, i, "SUPPLY_INVITATION_CANCELLED");
    return view(i);
  }

  @Transactional
  public AwardView accept(UUID workspace, UUID order, UUID invitation) {
    var o = access.lock(workspace, order);
    var i = find(order, invitation);
    own(i);
    return awards.acceptInvitation(o, i);
  }

  @Transactional
  public InvitationView reject(UUID workspace, UUID order, UUID invitation) {
    var o = access.lock(workspace, order);
    direct(o);
    var i = find(order, invitation);
    own(i);
    pending(i);
    Instant now = operations.now();
    if (!now.isBefore(i.getExpiresAt())) throw new BusinessRuleException("Invitation has expired.");
    i.respond("REJECTED", now);
    record(o, i, "SUPPLY_INVITATION_REJECTED");
    return view(i);
  }

  @Transactional(readOnly = true, timeout = 5)
  public PageResponse<InvitationView> list(UUID workspace, UUID order, Pageable page) {
    page = Pageables.sanitize(page, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    access.readVisible(workspace, order);
    return PageResponse.from(
        invitations
            .visible(
                order,
                authz.company().companyId(),
                authz.canWorkspace(workspace, "WORKSPACE:order.manage"),
                page)
            .map(this::view));
  }

  private SupplyInvitation find(UUID order, UUID id) {
    return invitations
        .findByIdAndOrderId(id, order)
        .orElseThrow(
            () -> new ResourceNotFoundException("Invitation was not found in this order."));
  }

  private void own(SupplyInvitation i) {
    if (!i.getSupplierCompanyId().equals(authz.company().companyId()))
      throw new AccessDeniedException("Invitation belongs to another supplier.");
  }

  private void pending(SupplyInvitation i) {
    if (!i.getStatus().equals("PENDING"))
      throw new ConflictException("Invitation is no longer pending.");
  }

  private void direct(SupplyOrder o) {
    if (!o.getStatus().equals("OPEN_DIRECT"))
      throw new ConflictException("Order must be open for direct supply.");
  }

  private InvitationView view(SupplyInvitation i) {
    return new InvitationView(
        i.getId(),
        i.getOrderId(),
        i.getSupplierCompanyId(),
        i.getSupplierProductId(),
        i.getOfferedUnitPrice(),
        i.getStatus(),
        i.getExpiresAt(),
        i.getRespondedAt());
  }

  private void record(SupplyOrder o, SupplyInvitation i, String event) {
    audit.record(
        actors.current().userId(),
        authz.company().companyId(),
        o.getWorkspaceId(),
        event,
        "SUPPLY_INVITATION",
        i.getId(),
        Map.of());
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
            "invitationId",
            i.getId(),
            "supplierCompanyId",
            i.getSupplierCompanyId()));
  }
}
