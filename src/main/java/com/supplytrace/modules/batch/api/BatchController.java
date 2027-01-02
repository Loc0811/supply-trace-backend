package com.supplytrace.modules.batch.api;

import com.supplytrace.modules.batch.api.BatchDtos.*;
import com.supplytrace.modules.batch.application.BatchService;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.SearchFilters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Batches")
@RequiredArgsConstructor
public class BatchController {
  private static final String WORKSPACE_READ =
      "@authz.canWorkspace(#workspaceId,'WORKSPACE:order.manage') or "
          + "@authz.canWorkspace(#workspaceId,'WORKSPACE:delivery.view') or "
          + "@authz.canWorkspace(#workspaceId,'WORKSPACE:receipt.confirm') or "
          + "@authz.canWorkspace(#workspaceId,'WORKSPACE:trace.publish')";
  private final BatchService batches;

  @GetMapping("/companies/{companyId}/batches")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public PageResponse<View> list(
      @PathVariable UUID companyId, @ModelAttribute SearchFilters.Batch filter, Pageable page) {
    return batches.list(companyId, filter, page);
  }

  @GetMapping("/companies/{companyId}/batches/{batchId}")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public View get(@PathVariable UUID companyId, @PathVariable UUID batchId) {
    return batches.get(companyId, batchId);
  }

  @GetMapping("/workspaces/{workspaceId}/batches")
  @PreAuthorize(WORKSPACE_READ)
  public PageResponse<View> workspace(
      @PathVariable UUID workspaceId, @ModelAttribute SearchFilters.Batch filter, Pageable page) {
    return batches.workspace(workspaceId, filter, page);
  }

  @GetMapping("/workspaces/{workspaceId}/batches/{batchId}")
  @PreAuthorize(WORKSPACE_READ)
  public View workspaceDetail(@PathVariable UUID workspaceId, @PathVariable UUID batchId) {
    return batches.workspaceDetail(workspaceId, batchId);
  }

  @PatchMapping("/companies/{companyId}/batches/{batchId}/preparation")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:batch.manage')")
  public View prepare(
      @PathVariable UUID companyId,
      @PathVariable UUID batchId,
      @Valid @RequestBody Preparation in) {
    return batches.prepare(companyId, batchId, in);
  }

  @PutMapping("/companies/{companyId}/batches/{batchId}/certificates")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:batch.manage')")
  public View certificates(
      @PathVariable UUID companyId,
      @PathVariable UUID batchId,
      @Valid @RequestBody Certificates in) {
    return batches.certificates(companyId, batchId, in);
  }

  @PostMapping("/companies/{companyId}/batches/{batchId}/ready")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:batch.manage')")
  public View ready(@PathVariable UUID companyId, @PathVariable UUID batchId) {
    return batches.ready(companyId, batchId);
  }
}
