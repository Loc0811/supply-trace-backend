package com.supplytrace.modules.catalog.api;

import com.supplytrace.modules.catalog.api.ProductDtos.*;
import com.supplytrace.modules.catalog.application.ProductService;
import com.supplytrace.shared.web.PageResponse;
import com.supplytrace.shared.web.SearchFilters;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
public class ProductController {
  private final ProductService products;

  @GetMapping("/companies/{companyId}/supplier-products")
  @PreAuthorize("@authz.isCompanyMember(#companyId)")
  public PageResponse<SupplierView> suppliers(
      @PathVariable UUID companyId, @ModelAttribute SearchFilters.Basic filter, Pageable page) {
    return products.suppliers(companyId, filter, page);
  }

  @PostMapping("/companies/{companyId}/supplier-products")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:supplier_product.manage')")
  @ResponseStatus(HttpStatus.CREATED)
  public SupplierView createSupplier(
      @PathVariable UUID companyId, @Valid @RequestBody SupplierCreate input) {
    return products.createSupplier(companyId, input);
  }

  @PatchMapping("/companies/{companyId}/supplier-products/{productId}")
  @PreAuthorize("@authz.canCompany(#companyId,'COMPANY:supplier_product.manage')")
  public SupplierView updateSupplier(
      @PathVariable UUID companyId,
      @PathVariable UUID productId,
      @Valid @RequestBody SupplierUpdate input) {
    return products.updateSupplier(companyId, productId, input);
  }

  @GetMapping("/workspaces/{workspaceId}/products")
  @PreAuthorize("@authz.isWorkspaceCompanyMember(#workspaceId)")
  public PageResponse<WorkspaceView> products(
      @PathVariable UUID workspaceId, @ModelAttribute SearchFilters.Basic filter, Pageable page) {
    return products.products(workspaceId, filter, page);
  }

  @PostMapping("/workspaces/{workspaceId}/products")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:product.manage')")
  @ResponseStatus(HttpStatus.CREATED)
  public WorkspaceView createProduct(
      @PathVariable UUID workspaceId, @Valid @RequestBody WorkspaceCreate input) {
    return products.createProduct(workspaceId, input);
  }

  @PatchMapping("/workspaces/{workspaceId}/products/{productId}")
  @PreAuthorize("@authz.canWorkspace(#workspaceId,'WORKSPACE:product.manage')")
  public WorkspaceView updateProduct(
      @PathVariable UUID workspaceId,
      @PathVariable UUID productId,
      @Valid @RequestBody WorkspaceUpdate input) {
    return products.updateProduct(workspaceId, productId, input);
  }
}
