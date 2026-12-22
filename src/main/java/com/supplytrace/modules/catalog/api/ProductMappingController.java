package com.supplytrace.modules.catalog.api;

import com.supplytrace.modules.catalog.api.ProductDtos.*;
import com.supplytrace.modules.catalog.application.ProductMappingService;
import com.supplytrace.modules.catalog.domain.MappingStatus;
import com.supplytrace.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/product-mappings")
@Tag(name = "Catalog")
@RequiredArgsConstructor
public class ProductMappingController {
  private final ProductMappingService mappings;

  @PostMapping
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:mapping.request')")
  @ResponseStatus(HttpStatus.CREATED)
  public MappingView request(
      @PathVariable UUID workspaceId, @Valid @RequestBody MappingRequest input) {
    return mappings.request(workspaceId, input);
  }

  @GetMapping
  @PreAuthorize("@authz.isWorkspaceCompanyMember(#workspaceId)")
  public PageResponse<MappingView> list(@PathVariable UUID workspaceId, Pageable page) {
    return mappings.list(workspaceId, page);
  }

  @PostMapping("/{mappingId}/approve")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:mapping.approve')")
  public MappingView approve(
      @PathVariable UUID workspaceId,
      @PathVariable UUID mappingId,
      @Valid @RequestBody(required = false) Review input) {
    return mappings.review(
        workspaceId, mappingId, MappingStatus.APPROVED, input == null ? null : input.note());
  }

  @PostMapping("/{mappingId}/reject")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:mapping.approve')")
  public MappingView reject(
      @PathVariable UUID workspaceId,
      @PathVariable UUID mappingId,
      @Valid @RequestBody(required = false) Review input) {
    return mappings.review(
        workspaceId, mappingId, MappingStatus.REJECTED, input == null ? null : input.note());
  }

  @PostMapping("/{mappingId}/disable")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:mapping.approve')")
  public MappingView disable(
      @PathVariable UUID workspaceId,
      @PathVariable UUID mappingId,
      @Valid @RequestBody(required = false) Review input) {
    return mappings.review(
        workspaceId, mappingId, MappingStatus.DISABLED, input == null ? null : input.note());
  }
}
