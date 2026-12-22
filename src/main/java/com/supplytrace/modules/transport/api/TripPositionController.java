package com.supplytrace.modules.transport.api;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Transport Execution")
@RequiredArgsConstructor
public class TripPositionController {
  private final com.supplytrace.modules.transport.application.TripPositionService positions;

  @GetMapping("/trips/{tripId}/latest-position")
  @PreAuthorize("@tripAccess.canViewTripAsParticipant(#tripId)")
  public JsonNode latest(@PathVariable UUID tripId) {
    return read(tripId);
  }

  @GetMapping("/workspaces/{workspaceId}/trips/{tripId}/latest-position")
  @PreAuthorize("@tripAccess.canViewPositionForWorkspace(#tripId,#workspaceId)")
  public JsonNode scoped(@PathVariable UUID workspaceId, @PathVariable UUID tripId) {
    return read(tripId);
  }

  private JsonNode read(UUID trip) {
    return positions.latest(trip);
  }
}
