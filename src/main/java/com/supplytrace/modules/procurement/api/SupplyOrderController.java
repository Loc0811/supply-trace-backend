package com.supplytrace.modules.procurement.api;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.procurement.api.ProcurementDtos.*;
import com.supplytrace.modules.procurement.application.SupplyOrderService;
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
@RequestMapping("/api/v1/workspaces/{workspaceId}/supply-orders")
@Tag(name = "Procurement")
@RequiredArgsConstructor
public class SupplyOrderController {
  private final SupplyOrderService orders;
  private final IdempotencyService idempotency;
  private final CurrentActorProvider actors;

  @PostMapping
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  @Idempotent("CREATE_SUPPLY_ORDER")
  public ResponseEntity<JsonNode> create(
      @PathVariable UUID workspaceId,
      @Valid @RequestBody Create in,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return idempotency.execute(
        actors.current().userId(),
        "CREATE_SUPPLY_ORDER",
        key,
        Map.of("workspaceId", workspaceId, "input", in),
        201,
        () -> orders.create(workspaceId, in));
  }

  @PatchMapping("/{orderId}")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  public OrderView update(
      @PathVariable UUID workspaceId, @PathVariable UUID orderId, @Valid @RequestBody Update in) {
    return orders.update(workspaceId, orderId, in);
  }

  @PostMapping("/{orderId}/publish")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  public OrderView publish(@PathVariable UUID workspaceId, @PathVariable UUID orderId) {
    return orders.publish(workspaceId, orderId);
  }

  @PostMapping("/{orderId}/switch-to-bidding")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  public OrderView switchToBidding(
      @PathVariable UUID workspaceId, @PathVariable UUID orderId, @Valid @RequestBody Deadline in) {
    return orders.switchToBidding(workspaceId, orderId, in);
  }

  @PostMapping("/{orderId}/cancel")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  public OrderView cancel(@PathVariable UUID workspaceId, @PathVariable UUID orderId) {
    return orders.cancel(workspaceId, orderId);
  }

  @GetMapping
  @PreAuthorize(
      "@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage') or"
          + " @authz.canWorkspace(#workspaceId,'WORKSPACE:order.respond')")
  public PageResponse<OrderView> list(
      @PathVariable UUID workspaceId, @ModelAttribute SearchFilters.Order filter, Pageable page) {
    return orders.list(workspaceId, filter, page);
  }

  @GetMapping("/{orderId}")
  @PreAuthorize(
      "@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage') or"
          + " @authz.canWorkspace(#workspaceId,'WORKSPACE:order.respond')")
  public OrderView get(@PathVariable UUID workspaceId, @PathVariable UUID orderId) {
    return orders.get(workspaceId, orderId);
  }
}
