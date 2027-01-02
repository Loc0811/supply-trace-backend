package com.supplytrace.modules.catalog.api;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.supplytrace.modules.catalog.domain.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import tools.jackson.databind.JsonNode;

public final class ProductDtos {
  private ProductDtos() {}

  public record SupplierCreate(
      @NotBlank @Size(max = 80) String code,
      @NotBlank @Size(max = 200) String name,
      @Size(max = 4000) String description,
      UUID imageFileId) {}

  public record SupplierUpdate(
      @Size(min = 1, max = 80) String code,
      @Size(min = 1, max = 200) String name,
      @Size(max = 4000) String description,
      CatalogStatus status,
      UUID imageFileId,
      Boolean clearImage) {}

  public record SupplierView(
      UUID id,
      UUID companyId,
      String code,
      String name,
      String description,
      String status,
      long version,
      UUID imageFileId,
      String imageUrl) {
    public static SupplierView from(SupplierProduct p) {
      return from(p, null);
    }

    public static SupplierView from(SupplierProduct p, String imageUrl) {
      return new SupplierView(
          p.getId(),
          p.getCompanyId(),
          p.getCode(),
          p.getName(),
          p.getDescription(),
          p.getStatus().name(),
          p.getVersion(),
          p.getImageFileId(),
          imageUrl);
    }
  }

  public record WorkspaceCreate(
      @NotBlank @Size(max = 80) String code,
      @NotBlank @Size(max = 200) String name,
      @NotNull UUID unitId,
      JsonNode specification,
      UUID imageFileId) {}

  public record WorkspaceUpdate(
      @Size(min = 1, max = 80) String code,
      @Size(min = 1, max = 200) String name,
      UUID unitId,
      JsonNode specification,
      CatalogStatus status,
      UUID imageFileId,
      Boolean clearImage) {}

  public record WorkspaceView(
      UUID id,
      UUID workspaceId,
      String code,
      String name,
      UUID unitId,
      JsonNode specification,
      String status,
      long version,
      UUID imageFileId,
      String imageUrl) {}

  public record MappingRequest(@NotNull UUID supplierProductId) {
    // Do not silently accept legacy requests that expect a target or automatic approval.
    @JsonAnySetter
    public void rejectUnknownField(String field, Object value) {
      throw new IllegalArgumentException("Only supplierProductId is accepted.");
    }
  }

  public record MappingProposalsRequest(
      @NotEmpty @Size(max = 50) List<@NotNull UUID> workspaceIds) {}

  public record MappingWorkspace(
      UUID workspaceId,
      String workspaceName,
      String ownerCompanyName,
      boolean canRequest,
      boolean hasPendingProposal,
      long approvedCount) {}

  public record ApproveRequest(
      UUID workspaceProductId,
      @Valid WorkspaceCreate newWorkspaceProduct,
      @Size(max = 2000) String note) {}

  public record Review(@Size(max = 2000) String note) {}

  public record MappingView(
      UUID id,
      UUID supplierProductId,
      UUID workspaceProductId,
      String status,
      UUID requestedBy,
      Instant requestedAt,
      UUID approvedBy,
      Instant approvedAt,
      String reviewNote,
      UUID workspaceId,
      UUID supplierCompanyId,
      String supplierCompanyName,
      String supplierProductCode,
      String supplierProductName,
      String supplierProductDescription,
      String supplierProductStatus,
      String workspaceProductCode,
      String workspaceProductName,
      String workspaceProductStatus,
      UUID unitId,
      String unitCode,
      String unitName) {}
}
