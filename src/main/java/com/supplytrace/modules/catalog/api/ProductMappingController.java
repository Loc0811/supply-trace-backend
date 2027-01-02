package com.supplytrace.modules.catalog.api;

import com.supplytrace.modules.catalog.api.ProductDtos.*;
import com.supplytrace.modules.catalog.application.ProductMappingService;
import com.supplytrace.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Catalog")
@RequiredArgsConstructor
public class ProductMappingController {
  private static final String SUPPLIER_PRODUCT =
      "/companies/{companyId}/supplier-products/{productId}";
  private static final String MAPPINGS = "/workspaces/{workspaceId}/product-mappings";

  private final ProductMappingService mappings;

  @GetMapping(SUPPLIER_PRODUCT + "/mapping-workspaces")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public List<MappingWorkspace> mappingWorkspaces(
      @PathVariable UUID companyId, @PathVariable UUID productId) {
    return mappings.mappingWorkspaces(companyId, productId);
  }

  @PostMapping(SUPPLIER_PRODUCT + "/mapping-proposals")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  @ResponseStatus(HttpStatus.CREATED)
  public List<MappingView> propose(
      @PathVariable UUID companyId,
      @PathVariable UUID productId,
      @Valid @RequestBody MappingProposalsRequest input) {
    return mappings.propose(companyId, productId, input.workspaceIds());
  }

  @PostMapping(MAPPINGS)
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:mapping.request')")
  @ResponseStatus(HttpStatus.CREATED)
  public MappingView request(
      @PathVariable UUID workspaceId, @Valid @RequestBody MappingRequest input) {
    return mappings.request(workspaceId, input);
  }

  @GetMapping(MAPPINGS)
  @PreAuthorize("@authz.isWorkspaceCompanyMember(#workspaceId)")
  public PageResponse<MappingView> list(
      @PathVariable UUID workspaceId,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) UUID workspaceProductId,
      Pageable page) {
    return mappings.list(workspaceId, status, workspaceProductId, page);
  }

  @PostMapping(MAPPINGS + "/{mappingId}/approve")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:mapping.approve')")
  public MappingView approve(
      @PathVariable UUID workspaceId,
      @PathVariable UUID mappingId,
      @Valid @RequestBody(required = false) ApproveRequest input) {
    return mappings.approve(
        workspaceId, mappingId, input == null ? new ApproveRequest(null, null, null) : input);
  }

  @PostMapping(MAPPINGS + "/{mappingId}/reject")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:mapping.approve')")
  public MappingView reject(
      @PathVariable UUID workspaceId,
      @PathVariable UUID mappingId,
      @Valid @RequestBody(required = false) Review input) {
    return mappings.reject(workspaceId, mappingId, input == null ? null : input.note());
  }

  @PostMapping(MAPPINGS + "/{mappingId}/disable")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:mapping.approve')")
  public MappingView disable(
      @PathVariable UUID workspaceId,
      @PathVariable UUID mappingId,
      @Valid @RequestBody(required = false) Review input) {
    return mappings.disable(workspaceId, mappingId, input == null ? null : input.note());
  }
}
