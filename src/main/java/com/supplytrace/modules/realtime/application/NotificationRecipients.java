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
      case "COMPANY_MEMBER_JOINED" -> {
        result.addAll(company(e.aggregateId(), "COMPANY:member.manage"));
        UUID joined = e.uuid("userId");
        if (joined != null && queries.activeMember(e.aggregateId(), joined)) result.add(joined);
      }
      case "SUPPLY_BID_SUBMITTED" -> result.addAll(workspace(ws, "WORKSPACE:order.manage", true));
      case "SUPPLY_ORDER_AWARDED", "SUPPLY_AWARD_REVOKED" -> {
        result.addAll(workspace(ws, "WORKSPACE:order.manage", true));
        result.addAll(company(e.uuid("supplierCompanyId"), "COMPANY:batch.manage"));
      }
      case "TRANSPORT_AWARDED", "TRANSPORT_AWARD_REVOKED" -> {
        var t = queries.trip(e.aggregateId());
        organizers(result, t);
        UUID carrier = queries.awardedCarrier(e.uuid("selectionId"));
        result.addAll(company(carrier, "COMPANY:transport.bid"));
        result.addAll(company(carrier, "COMPANY:transport.dispatch"));
      }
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
