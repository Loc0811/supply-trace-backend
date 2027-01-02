package com.supplytrace.modules.realtime.application;

import com.supplytrace.modules.access.application.AuthorizationService;
import com.supplytrace.modules.realtime.infrastructure.NotificationQueries;
import com.supplytrace.shared.events.DomainEvent;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class NotificationRecipients {
  private final AuthorizationService authz;
  private final NotificationQueries queries;

  public Set<UUID> users(DomainEvent e) {
    Set<UUID> result = new HashSet<>();
    UUID ws = e.uuid("workspaceId");
    switch (e.type()) {
      case "COMPANY_JOIN_REQUESTED" ->
          result.addAll(company(e.aggregateId(), "COMPANY:member.manage"));
      case "COMPANY_JOIN_REJECTED" -> {
        UUID user = e.uuid("userId");
        if (queries.activeUser(user)) result.add(user);
      }
      case "COMPANY_MEMBER_JOINED" -> {
        result.addAll(company(e.aggregateId(), "COMPANY:member.manage"));
        UUID joined = e.uuid("userId");
        if (joined != null && queries.activeMember(e.aggregateId(), joined)) result.add(joined);
      }
      case "COMPANY_OWNERSHIP_TRANSFER_REQUESTED", "COMPANY_OWNERSHIP_TRANSFER_CANCELLED" -> {
        UUID to = e.uuid("toUserId");
        if (to != null && queries.activeMember(e.aggregateId(), to)) result.add(to);
      }
      case "COMPANY_OWNERSHIP_TRANSFER_REJECTED" -> {
        UUID from = e.uuid("fromUserId");
        if (from != null && queries.activeMember(e.aggregateId(), from)) result.add(from);
      }
      case "COMPANY_OWNERSHIP_TRANSFERRED" -> {
        UUID from = e.uuid("fromUserId");
        UUID to = e.uuid("toUserId");
        if (from != null && queries.activeMember(e.aggregateId(), from)) result.add(from);
        if (to != null && queries.activeMember(e.aggregateId(), to)) result.add(to);
        result.addAll(company(e.aggregateId(), "COMPANY:member.manage"));
      }
      case "WORKSPACE_JOIN_REQUESTED" ->
          result.addAll(workspace(ws, "WORKSPACE:settings.manage", true));
      case "WORKSPACE_JOIN_APPROVED", "WORKSPACE_JOIN_REJECTED" ->
          result.addAll(company(e.uuid("companyId"), "COMPANY:workspace.join"));
      case "MAPPING_REQUESTED" -> result.addAll(workspace(ws, "WORKSPACE:mapping.approve", false));
      case "MAPPING_APPROVED", "MAPPING_REJECTED", "MAPPING_DISABLED" -> {
        UUID supplierCompany = e.uuid("supplierCompanyId");
        result.addAll(company(supplierCompany, "COMPANY:supplier_product.manage"));
        UUID requestedBy = e.uuid("requestedBy");
        if (supplierCompany != null
            && requestedBy != null
            && queries.activeMember(supplierCompany, requestedBy)) result.add(requestedBy);
      }
      case "SUPPLY_INVITATION_SENT", "SUPPLY_INVITATION_CANCELLED" ->
          result.addAll(
              queries.workspaceCompanyUsers(
                  ws, e.uuid("supplierCompanyId"), "WORKSPACE:order.respond"));
      case "SUPPLY_INVITATION_REJECTED" ->
          result.addAll(workspace(ws, "WORKSPACE:order.manage", false));
      case "SUPPLY_ORDER_PUBLISHED" -> {
        if ("BIDDING".equals(e.text("selectionMethod")))
          result.addAll(queries.eligibleBidSuppliers(ws, e.uuid("workspaceProductId")));
      }
      case "SUPPLY_ORDER_BIDDING_OPENED" ->
          result.addAll(queries.eligibleBidSuppliers(ws, e.uuid("workspaceProductId")));
      case "SUPPLY_BID_SUBMITTED" -> result.addAll(workspace(ws, "WORKSPACE:order.manage", false));
      case "SUPPLY_ORDER_AWARDED", "SUPPLY_AWARD_REVOKED" -> {
        result.addAll(workspace(ws, "WORKSPACE:order.manage", false));
        result.addAll(company(e.uuid("supplierCompanyId"), "COMPANY:batch.manage"));
      }
      case "TRANSPORT_INVITED", "TRANSPORT_INVITATION_CANCELLED" -> {
        UUID carrier = queries.invitedCarrier(e.uuid("selectionId"));
        result.addAll(company(carrier, "COMPANY:transport.bid"));
      }
      case "TRANSPORT_INVITATION_REJECTED", "TRANSPORT_BID_SUBMITTED" ->
          organizers(result, queries.trip(e.aggregateId()));
      case "TRANSPORT_AWARDED", "TRANSPORT_AWARD_REVOKED" -> {
        var t = queries.trip(e.aggregateId());
        organizers(result, t);
        UUID carrier = queries.awardedCarrier(e.uuid("selectionId"));
        result.addAll(company(carrier, "COMPANY:transport.bid"));
        result.addAll(company(carrier, "COMPANY:transport.dispatch"));
      }
      case "TRIP_ASSIGNED" -> result.addAll(queries.driver(e.aggregateId()));
      case "TRIP_STARTED" -> {
        var t = queries.trip(e.aggregateId());
        organizers(result, t);
        result.addAll(company((UUID) t.get("carrier_company_id"), "COMPANY:transport.dispatch"));
        result.addAll(queries.driver(e.aggregateId()));
        for (UUID w : queries.workspaces(e.aggregateId()))
          result.addAll(workspace(w, "WORKSPACE:delivery.view", false));
      }
      case "TRIP_STOP_ARRIVED", "GOODS_RECEIVED" -> {
        result.addAll(workspace(ws, "WORKSPACE:delivery.view", false));
        result.addAll(workspace(ws, "WORKSPACE:receipt.confirm", false));
      }
      case "CERTIFICATE_SUBMITTED" ->
          result.addAll(company(e.uuid("companyId"), "COMPANY:certificate.approve"));
      case "CERTIFICATE_APPROVED", "CERTIFICATE_REJECTED" -> {
        UUID companyId = e.uuid("companyId");
        result.addAll(company(companyId, "COMPANY:certificate.submit"));
        UUID submittedBy = e.uuid("submittedBy");
        if (companyId != null
            && submittedBy != null
            && queries.activeMember(companyId, submittedBy)) result.add(submittedBy);
      }
      case "CERTIFICATE_REVOKED" ->
          result.addAll(company(e.uuid("companyId"), "COMPANY:certificate.submit"));
      case "JOURNAL_SUBMITTED" ->
          result.addAll(company(e.uuid("companyId"), "COMPANY:journal.approve"));
      case "JOURNAL_APPROVED", "JOURNAL_REJECTED" -> {
        UUID companyId = e.uuid("companyId");
        result.addAll(company(companyId, "COMPANY:journal.submit"));
        UUID submittedBy = e.uuid("submittedBy");
        if (companyId != null
            && submittedBy != null
            && queries.activeMember(companyId, submittedBy)) result.add(submittedBy);
      }
      case "AI_EXTRACTION_COMPLETED", "AI_EXTRACTION_FAILED" -> {
        UUID user = queries.requestedBy(e.aggregateId());
        if (user != null) result.add(user);
      }
      default -> {}
    }
    return result;
  }

  private void organizers(Set<UUID> result, Map<String, Object> t) {
    result.addAll(company((UUID) t.get("organizer_company_id"), "COMPANY:supply_trip.manage"));
    result.addAll(company((UUID) t.get("organizer_company_id"), "COMPANY:pickup_trip.manage"));
  }

  private Set<UUID> company(UUID id, String permission) {
    return id == null ? Set.of() : authz.usersForCompany(id, permission);
  }

  private Set<UUID> workspace(UUID id, String permission, boolean owner) {
    return id == null ? Set.of() : authz.usersForWorkspace(id, permission, owner);
  }
}
