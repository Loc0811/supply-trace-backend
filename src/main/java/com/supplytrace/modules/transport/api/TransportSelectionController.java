package com.supplytrace.modules.transport.api;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.transport.application.TransportSelectionService;
import com.supplytrace.modules.transport.application.TransportSelectionService.*;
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
@RequestMapping("/api/v1")
@Tag(name = "Transport Selection")
@RequiredArgsConstructor
public class TransportSelectionController {
  private final TransportSelectionService selection;
  private final IdempotencyService idempotency;
  private final CurrentActorProvider actors;

  @PostMapping("/trips/{tripId}/dispatch-internal")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  public void internal(@PathVariable UUID tripId) {
    selection.internal(tripId);
  }

  @PostMapping("/trips/{tripId}/invitations")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  @Idempotent("INVITE_TRANSPORT")
  public ResponseEntity<JsonNode> invite(
      @PathVariable UUID tripId,
      @Valid @RequestBody TripDtos.Invitation in,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return execute("INVITE_TRANSPORT", tripId, key, in, 201, () -> selection.invite(tripId, in));
  }

  @PostMapping("/trips/{tripId}/invitations/{invitationId}/cancel")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  public InvitationView cancel(@PathVariable UUID tripId, @PathVariable UUID invitationId) {
    return selection.cancelInvite(tripId, invitationId);
  }

  @PostMapping("/trips/{tripId}/invitations/{invitationId}/accept")
  @PreAuthorize("@tripAccess.canBidTransport()")
  @Idempotent("ACCEPT_TRANSPORT")
  public ResponseEntity<JsonNode> accept(
      @PathVariable UUID tripId,
      @PathVariable UUID invitationId,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return execute(
        "ACCEPT_TRANSPORT",
        tripId,
        key,
        invitationId,
        200,
        () -> selection.respond(tripId, invitationId, true));
  }

  @PostMapping("/trips/{tripId}/invitations/{invitationId}/reject")
  @PreAuthorize("@tripAccess.canBidTransport()")
  public Object reject(@PathVariable UUID tripId, @PathVariable UUID invitationId) {
    return selection.respond(tripId, invitationId, false);
  }

  @PostMapping("/trips/{tripId}/open-bidding")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  public void open(@PathVariable UUID tripId, @Valid @RequestBody TripDtos.Deadline in) {
    selection.open(tripId, in);
  }

  @PostMapping("/trips/{tripId}/bids")
  @PreAuthorize("@tripAccess.canBidTransport()")
  public BidView bid(@PathVariable UUID tripId, @Valid @RequestBody TripDtos.Bid in) {
    return selection.bid(tripId, in);
  }

  @PostMapping("/trips/{tripId}/bids/withdraw")
  @PreAuthorize("@tripAccess.canBidTransport()")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  public void withdraw(@PathVariable UUID tripId) {
    selection.withdraw(tripId);
  }

  @PostMapping("/trips/{tripId}/close-bidding")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  public void close(@PathVariable UUID tripId) {
    selection.close(tripId);
  }

  @PostMapping("/trips/{tripId}/award")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  @Idempotent("AWARD_TRANSPORT")
  public ResponseEntity<JsonNode> award(
      @PathVariable UUID tripId,
      @Valid @RequestBody TripDtos.Award in,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return execute("AWARD_TRANSPORT", tripId, key, in, 201, () -> selection.award(tripId, in));
  }

  @PostMapping("/trips/{tripId}/awards/{awardId}/revoke")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  @Idempotent("REVOKE_TRANSPORT")
  public ResponseEntity<JsonNode> revoke(
      @PathVariable UUID tripId,
      @PathVariable UUID awardId,
      @Valid @RequestBody TripDtos.Revoke in,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return execute(
        "REVOKE_TRANSPORT",
        tripId,
        key,
        Map.of("awardId", awardId, "input", in),
        200,
        () -> selection.revoke(tripId, awardId, in));
  }

  @GetMapping("/trips/{tripId}/invitations")
  @PreAuthorize("@tripAccess.canReadSelection(#tripId)")
  public List<InvitationView> invites(@PathVariable UUID tripId) {
    return selection.invitations(tripId);
  }

  @GetMapping("/trips/{tripId}/bids")
  @PreAuthorize("@tripAccess.canReadSelection(#tripId)")
  public List<BidView> bids(@PathVariable UUID tripId) {
    return selection.bids(tripId);
  }

  @GetMapping("/trips/{tripId}/awards")
  @PreAuthorize("@tripAccess.canReadSelection(#tripId)")
  public List<AwardView> awards(@PathVariable UUID tripId) {
    return selection.awards(tripId);
  }

  @GetMapping("/transport-market/trips")
  @PreAuthorize("@tripAccess.canBidTransport()")
  public PageResponse<MarketView> market(@RequestParam(required = false) String q, Pageable page) {
    return selection.market(q, page);
  }

  @GetMapping("/transport-market/invitations")
  @PreAuthorize("@tripAccess.canBidTransport()")
  public PageResponse<InvitationView> mine(Pageable page) {
    return selection.mine(page);
  }

  private ResponseEntity<JsonNode> execute(
      String op,
      UUID trip,
      String key,
      Object input,
      int code,
      java.util.function.Supplier<?> action) {
    return idempotency.execute(
        actors.current().userId(), op, key, Map.of("tripId", trip, "input", input), code, action);
  }
}
