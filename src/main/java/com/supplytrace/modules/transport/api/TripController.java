package com.supplytrace.modules.transport.api;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.transport.api.TripDtos.*;
import com.supplytrace.modules.transport.application.TripManifestService;
import com.supplytrace.modules.transport.application.TripQueryService;
import com.supplytrace.shared.idempotency.*;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.SearchFilters;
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
@Tag(name = "Transport")
@RequiredArgsConstructor
public class TripController {
  private final TripManifestService trips;
  private final TripQueryService queries;
  private final IdempotencyService idempotency;
  private final CurrentActorProvider actors;

  @PostMapping("/trips")
  @PreAuthorize("isAuthenticated()")
  @Idempotent("CREATE_TRIP")
  public ResponseEntity<JsonNode> create(
      @Valid @RequestBody Create in,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return idempotency.execute(
        actors.current().userId(), "CREATE_TRIP", key, in, 201, () -> trips.create(in));
  }

  @PostMapping("/trips/{tripId}/stops")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  public StopView stop(@PathVariable UUID tripId, @Valid @RequestBody Stop in) {
    return trips.addStop(tripId, in);
  }

  @PutMapping("/trips/{tripId}/stops/order")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  public View reorderStops(@PathVariable UUID tripId, @Valid @RequestBody StopOrder in) {
    return trips.reorderStops(tripId, in);
  }

  @DeleteMapping("/trips/{tripId}/stops/{stopId}")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void removeStop(@PathVariable UUID tripId, @PathVariable UUID stopId) {
    trips.removeStop(tripId, stopId);
  }

  @PostMapping("/trips/{tripId}/batches")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  public CargoView cargo(@PathVariable UUID tripId, @Valid @RequestBody Cargo in) {
    return trips.addCargo(tripId, in);
  }

  @DeleteMapping("/trips/{tripId}/batches/{tripBatchId}")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  public void remove(@PathVariable UUID tripId, @PathVariable UUID tripBatchId) {
    trips.removeCargo(tripId, tripBatchId);
  }

  @PostMapping("/trips/{tripId}/lock-manifest")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  public View lock(@PathVariable UUID tripId) {
    return trips.lockManifest(tripId);
  }

  @PostMapping("/trips/{tripId}/cancel")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
  public void cancel(@PathVariable UUID tripId) {
    trips.cancel(tripId);
  }

  @GetMapping("/trips")
  @PreAuthorize("isAuthenticated()")
  public PageResponse<Summary> list(@ModelAttribute SearchFilters.Trip filter, Pageable page) {
    return queries.list(filter, page);
  }

  @GetMapping("/workspaces/{workspaceId}/trips")
  @PreAuthorize(
      "@authz.canWorkspace(#workspaceId,'WORKSPACE:delivery.view') or"
          + " @authz.canWorkspace(#workspaceId,'WORKSPACE:receipt.confirm')")
  public PageResponse<Summary> workspaceTrips(
      @PathVariable UUID workspaceId, @ModelAttribute SearchFilters.Trip filter, Pageable page) {
    return queries.workspace(workspaceId, filter, page);
  }

  @GetMapping("/trips/{tripId}/events")
  @PreAuthorize("@tripAccess.canViewTripAsParticipant(#tripId)")
  public PageResponse<EventView> events(@PathVariable UUID tripId, Pageable page) {
    return queries.events(tripId, null, page);
  }

  @GetMapping("/workspaces/{workspaceId}/trips/{tripId}/events")
  @PreAuthorize("@tripAccess.canViewTripForWorkspace(#tripId,#workspaceId)")
  public PageResponse<EventView> workspaceEvents(
      @PathVariable UUID workspaceId, @PathVariable UUID tripId, Pageable page) {
    return queries.events(tripId, workspaceId, page);
  }

  @GetMapping("/trips/{tripId}")
  @PreAuthorize("@tripAccess.canViewTripAsParticipant(#tripId)")
  public View get(@PathVariable UUID tripId) {
    return trips.get(tripId, null);
  }

  @GetMapping("/workspaces/{workspaceId}/trips/{tripId}")
  @PreAuthorize("@tripAccess.canViewTripForWorkspace(#tripId,#workspaceId)")
  public View scoped(@PathVariable UUID workspaceId, @PathVariable UUID tripId) {
    return trips.get(tripId, workspaceId);
  }
}
