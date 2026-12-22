package com.supplytrace.modules.catalog.api;

import com.supplytrace.modules.catalog.domain.*;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import tools.jackson.databind.JsonNode;

public final class ProductDtos {
  private ProductDtos() {}

  public record SupplierCreate(
      @NotBlank @Size(max = 80) String code,
      @NotBlank @Size(max = 200) String name,
      @Size(max = 4000) String description) {}

  public record SupplierUpdate(
      @Size(min = 1, max = 80) String code,
      @Size(min = 1, max = 200) String name,
      @Size(max = 4000) String description,
      CatalogStatus status) {}

  public record SupplierView(
      UUID id,
      UUID companyId,
      String code,
      String name,
      String description,
      String status,
      long version) {
    public static SupplierView from(SupplierProduct p) {
      return new SupplierView(
          p.getId(),
          p.getCompanyId(),
          p.getCode(),
          p.getName(),
          p.getDescription(),
          p.getStatus().name(),
          p.getVersion());
    }
  }

  public record WorkspaceCreate(
      @NotBlank @Size(max = 80) String code,
      @NotBlank @Size(max = 200) String name,
      @NotNull UUID unitId,
      JsonNode specification) {}

  public record WorkspaceUpdate(
      @Size(min = 1, max = 80) String code,
      @Size(min = 1, max = 200) String name,
      UUID unitId,
      JsonNode specification,
      CatalogStatus status) {}

  public record WorkspaceView(
      UUID id,
      UUID workspaceId,
      String code,
      String name,
      UUID unitId,
      JsonNode specification,
      String status,
      long version) {}

  public record MappingRequest(@NotNull UUID supplierProductId, @NotNull UUID workspaceProductId) {}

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
      String reviewNote) {
    public static MappingView from(ProductMapping m) {
      return new MappingView(
          m.getId(),
          m.getSupplierProductId(),
          m.getWorkspaceProductId(),
          m.getStatus().name(),
          m.getRequestedBy(),
          m.getRequestedAt(),
          m.getApprovedBy(),
          m.getApprovedAt(),
          m.getReviewNote());
    }
  }
}
