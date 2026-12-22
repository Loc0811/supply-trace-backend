package com.supplytrace.modules.procurement.api;

import com.supplytrace.modules.procurement.api.ProcurementDtos.*;
import com.supplytrace.modules.procurement.application.SupplyBiddingService;
import com.supplytrace.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/supply-orders/{orderId}")
@Tag(name = "Procurement")
@RequiredArgsConstructor
public class SupplyBiddingController {
  private final SupplyBiddingService bidding;

  @PostMapping("/bids")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.respond')")
  public BidView bid(
      @PathVariable UUID workspaceId, @PathVariable UUID orderId, @Valid @RequestBody BidInput in) {
    return bidding.submit(workspaceId, orderId, in);
  }

  @PostMapping("/bids/withdraw")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.respond')")
  public BidView withdraw(@PathVariable UUID workspaceId, @PathVariable UUID orderId) {
    return bidding.withdraw(workspaceId, orderId);
  }

  @GetMapping("/bids")
  @PreAuthorize(
      "@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage') or"
          + " @authz.canWorkspace(#workspaceId,'WORKSPACE:order.respond')")
  public PageResponse<BidView> list(
      @PathVariable UUID workspaceId, @PathVariable UUID orderId, Pageable page) {
    return bidding.list(workspaceId, orderId, page);
  }

  @PostMapping("/close-bidding")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  public OrderView close(@PathVariable UUID workspaceId, @PathVariable UUID orderId) {
    return bidding.close(workspaceId, orderId);
  }

  @PostMapping("/reopen-bidding")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage')")
  public OrderView reopen(
      @PathVariable UUID workspaceId, @PathVariable UUID orderId, @Valid @RequestBody Deadline in) {
    return bidding.reopen(workspaceId, orderId, in);
  }
}
