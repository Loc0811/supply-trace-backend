package com.supplytrace.modules.transport.api;

import com.supplytrace.modules.transport.api.TripPlanningDtos.*;
import com.supplytrace.modules.transport.application.TripPlanningService;
import com.supplytrace.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/trips")
@RequiredArgsConstructor
@Tag(name = "Transport")
public class TripPlanningController {
  private final TripPlanningService planning;

  @GetMapping("/pickup-options")
  @PreAuthorize("isAuthenticated()")
  public PageResponse<PickupOption> pickups(Pageable page) {
    return planning.pickups(page);
  }

  @GetMapping("/{tripId}/delivery-options")
  @PreAuthorize("@tripAccess.canManageTrip(#tripId)")
  public PageResponse<DeliveryOption> deliveries(@PathVariable UUID tripId, Pageable page) {
    return planning.deliveries(tripId, page);
  }
}
