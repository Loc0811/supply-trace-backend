package com.supplytrace.modules.receiving.api;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.receiving.api.ReceivingDtos.*;
import com.supplytrace.modules.receiving.application.ReceivingService;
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
@RequestMapping("/api/v1/workspaces/{workspaceId}")
@Tag(name = "Receiving")
@RequiredArgsConstructor
public class ReceivingController {
  private final ReceivingService receiving;
  private final IdempotencyService idempotency;
  private final CurrentActorProvider actors;

  @PostMapping("/batches/{batchId}/receipt")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:receipt.confirm')")
  @Idempotent("CONFIRM_RECEIPT")
  public ResponseEntity<JsonNode> confirm(
      @PathVariable UUID workspaceId,
      @PathVariable UUID batchId,
      @Valid @RequestBody Confirm in,
      @RequestHeader("Idempotency-Key") String key) {
    return idempotency.execute(
        actors.current().userId(),
        "CONFIRM_RECEIPT",
        key,
        Map.of("workspaceId", workspaceId, "batchId", batchId, "input", in),
        201,
        () -> receiving.confirm(workspaceId, batchId, in));
  }

  @GetMapping("/receipts")
  @PreAuthorize(
      "@authz.canWorkspace(#workspaceId,'WORKSPACE:receipt.confirm') or"
          + " @authz.canWorkspace(#workspaceId,'WORKSPACE:inventory.view')")
  public PageResponse<ReceiptView> list(@PathVariable UUID workspaceId, Pageable page) {
    return receiving.list(workspaceId, page);
  }

  @GetMapping("/receipts/{receiptId}")
  @PreAuthorize(
      "@authz.canWorkspace(#workspaceId,'WORKSPACE:receipt.confirm') or"
          + " @authz.canWorkspace(#workspaceId,'WORKSPACE:inventory.view')")
  public ReceiptView get(@PathVariable UUID workspaceId, @PathVariable UUID receiptId) {
    return receiving.get(workspaceId, receiptId);
  }

  @GetMapping("/inventory/entries")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:inventory.view')")
  public PageResponse<EntryView> entries(
      @PathVariable UUID workspaceId,
      @RequestParam(required = false) UUID workspaceProductId,
      Pageable page) {
    return receiving.entries(workspaceId, workspaceProductId, page);
  }

  @GetMapping("/inventory/summary")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:inventory.view')")
  public Map<String, Object> summary(@PathVariable UUID workspaceId) {
    return receiving.summary(workspaceId);
  }
}
