package com.supplytrace.modules.trace.api;

import com.supplytrace.modules.identity.application.CurrentActorProvider;
import com.supplytrace.modules.trace.api.TraceDtos.Publication;
import com.supplytrace.modules.trace.application.TracePublicationService;
import com.supplytrace.shared.idempotency.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/batches/{batchId}/trace-publication")
@PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:trace.publish')")
@Tag(name = "Trace Publications")
@RequiredArgsConstructor
public class TracePublicationController {
  private final TracePublicationService service;
  private final IdempotencyService idempotency;
  private final CurrentActorProvider actors;

  @GetMapping
  public Publication get(@PathVariable UUID workspaceId, @PathVariable UUID batchId) {
    return service.get(workspaceId, batchId);
  }

  @PostMapping
  @Idempotent("PUBLISH_TRACE")
  public ResponseEntity<JsonNode> publish(
      @PathVariable UUID workspaceId,
      @PathVariable UUID batchId,
      @RequestHeader(value = "Idempotency-Key", required = false) String key) {
    return idempotency.execute(
        actors.current().userId(),
        "PUBLISH_TRACE",
        key,
        Map.of("workspaceId", workspaceId, "batchId", batchId),
        200,
        () -> service.publish(workspaceId, batchId));
  }

  @PostMapping("/suspend")
  public Publication suspend(@PathVariable UUID workspaceId, @PathVariable UUID batchId) {
    return service.status(workspaceId, batchId, false);
  }

  @PostMapping("/resume")
  public Publication resume(@PathVariable UUID workspaceId, @PathVariable UUID batchId) {
    return service.status(workspaceId, batchId, true);
  }
}
