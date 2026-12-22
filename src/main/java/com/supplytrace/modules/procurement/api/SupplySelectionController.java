package com.supplytrace.modules.procurement.api;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.procurement.api.ProcurementDtos.*;
import com.supplytrace.modules.procurement.application.*;
import com.supplytrace.shared.idempotency.*;
import com.supplytrace.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/supply-orders/{orderId}")
@Tag(name = "Procurement")
@RequiredArgsConstructor
public class SupplySelectionController {
  private final SupplyInvitationService invitations;
  private final SupplyAwardService awards;
  private final IdempotencyService idempotency;
  private final CurrentActorProvider actors;

  @PostMapping("/invitations")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  @Idempotent("INVITE_SUPPLY")
  public ResponseEntity<JsonNode> invite(
      @PathVariable UUID workspaceId,
      @PathVariable UUID orderId,
      @Valid @RequestBody Invite in,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return execute(
        "INVITE_SUPPLY",
        workspaceId,
        orderId,
        key,
        in,
        201,
        () -> invitations.invite(workspaceId, orderId, in));
  }

  @GetMapping("/invitations")
  @PreAuthorize(
      "@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage') or"
          + " @authz.canWorkspace(#workspaceId,'WORKSPACE:order.respond')")
  public PageResponse<InvitationView> list(
      @PathVariable UUID workspaceId, @PathVariable UUID orderId, Pageable page) {
    return invitations.list(workspaceId, orderId, page);
  }

  @PostMapping("/invitations/{invitationId}/cancel")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  public InvitationView cancel(
      @PathVariable UUID workspaceId, @PathVariable UUID orderId, @PathVariable UUID invitationId) {
    return invitations.cancel(workspaceId, orderId, invitationId);
  }

  @PostMapping("/invitations/{invitationId}/accept")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.respond')")
  @Idempotent("ACCEPT_SUPPLY_INVITATION")
  public ResponseEntity<JsonNode> accept(
      @PathVariable UUID workspaceId,
      @PathVariable UUID orderId,
      @PathVariable UUID invitationId,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return execute(
        "ACCEPT_SUPPLY_INVITATION",
        workspaceId,
        orderId,
        key,
        invitationId,
        200,
        () -> invitations.accept(workspaceId, orderId, invitationId));
  }

  @PostMapping("/invitations/{invitationId}/reject")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.respond')")
  public InvitationView reject(
      @PathVariable UUID workspaceId, @PathVariable UUID orderId, @PathVariable UUID invitationId) {
    return invitations.reject(workspaceId, orderId, invitationId);
  }

  @PostMapping("/award")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  @Idempotent("AWARD_SUPPLY_ORDER")
  public ResponseEntity<JsonNode> award(
      @PathVariable UUID workspaceId,
      @PathVariable UUID orderId,
      @Valid @RequestBody AwardInput in,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return execute(
        "AWARD_SUPPLY_ORDER",
        workspaceId,
        orderId,
        key,
        in,
        201,
        () -> awards.award(workspaceId, orderId, in));
  }

  @PostMapping("/awards/{awardId}/revoke")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  @Idempotent("REVOKE_SUPPLY_AWARD")
  public ResponseEntity<JsonNode> revoke(
      @PathVariable UUID workspaceId,
      @PathVariable UUID orderId,
      @PathVariable UUID awardId,
      @Valid @RequestBody Revoke in,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return execute(
        "REVOKE_SUPPLY_AWARD",
        workspaceId,
        orderId,
        key,
        Map.of("awardId", awardId, "input", in),
        200,
        () -> awards.revoke(workspaceId, orderId, awardId, in));
  }

  @GetMapping("/awards")
  @PreAuthorize(
      "@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage') or"
          + " @authz.canWorkspace(#workspaceId,'WORKSPACE:order.respond')")
  public PageResponse<AwardView> history(
      @PathVariable UUID workspaceId, @PathVariable UUID orderId, Pageable page) {
    return awards.list(workspaceId, orderId, page);
  }

  private ResponseEntity<JsonNode> execute(
      String op,
      UUID workspace,
      UUID order,
      String key,
      Object input,
      int status,
      java.util.function.Supplier<?> action) {
    return idempotency.execute(
        actors.current().userId(),
        op,
        key,
        Map.of("workspaceId", workspace, "orderId", order, "input", input),
        status,
        action);
  }
}
