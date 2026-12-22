package com.supplytrace.modules.production.api;

import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import tools.jackson.databind.JsonNode;

public final class ProductionDtos {
  private ProductionDtos() {}

  public record CycleCreate(
      @NotNull UUID supplierProductId,
      @NotBlank @Size(max = 200) String name,
      @NotBlank @Pattern(regexp = "CROP|LIVESTOCK|AQUACULTURE|PACKAGING_BATCH")
          String productionType,
      UUID locationId,
      @NotNull LocalDate startedOn,
      LocalDate expectedEndOn) {}

  public record CycleUpdate(
      @Size(min = 1, max = 200) String name,
      UUID locationId,
      LocalDate expectedEndOn,
      LocalDate endedOn,
      @Pattern(regexp = "ACTIVE|COMPLETED|CANCELLED") String status,
      Long version) {}

  public record CycleView(
      UUID id,
      UUID supplierProductId,
      String name,
      String productionType,
      UUID locationId,
      LocalDate startedOn,
      LocalDate expectedEndOn,
      LocalDate endedOn,
      String status,
      long version) {}

  public record TypeCreate(
      @NotBlank @Size(max = 80) String code, @NotBlank @Size(max = 150) String name) {}

  public record TypeUpdate(
      @Size(min = 1, max = 150) String name, @Pattern(regexp = "ACTIVE|INACTIVE") String status) {}

  public record TypeView(UUID id, String code, String name, String status) {}

  public record VersionCreate(@NotNull JsonNode fieldSchema) {}

  public record VersionView(
      UUID id, UUID activityTypeId, int versionNumber, JsonNode fieldSchema, Instant createdAt) {}

  public record JournalInput(
      @NotNull UUID activityTypeVersionId,
      @NotNull Instant occurredAt,
      @NotNull JsonNode data,
      @NotBlank @Pattern(regexp = "DRAFT|SUBMITTED") String status,
      @Size(max = 20) List<@NotNull UUID> fileIds,
      @Size(max = 2000) String amendmentReason) {}

  public record Review(@Size(max = 2000) String note) {}

  public record RevisionView(
      UUID id,
      int revisionNumber,
      UUID activityTypeVersionId,
      Instant occurredAt,
      JsonNode data,
      String status,
      boolean published,
      UUID submittedBy,
      UUID reviewedBy,
      Instant reviewedAt,
      String reviewNote,
      String amendmentReason,
      List<UUID> fileIds) {}

  public record JournalView(
      UUID id,
      UUID productionCycleId,
      RevisionView latestRevision,
      RevisionView publishedRevision) {}
}
