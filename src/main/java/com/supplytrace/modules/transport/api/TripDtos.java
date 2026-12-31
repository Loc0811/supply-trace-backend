package com.supplytrace.modules.transport.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import tools.jackson.databind.JsonNode;

public final class TripDtos {
  private TripDtos() {}

  public record Create(
      @NotNull UUID pickupSupplierCompanyId,
      @NotNull UUID pickupLocationId,
      @Pattern(regexp = "INTERNAL|DIRECT|BIDDING") String selectionMethod,
      Instant bidDeadline) {}

  public record Stop(
      @NotNull UUID workspaceId,
      @NotNull UUID destinationLocationId,
      @Positive Integer sequenceNumber) {}

  public record StopOrder(@NotEmpty List<@NotNull UUID> stopIds) {}

  public record Cargo(
      @NotNull UUID stopId,
      @NotNull UUID batchId,
      @NotNull @DecimalMin("0.001") @Digits(integer = 15, fraction = 3)
          BigDecimal transportWeightKg) {}

  public record StopView(
      UUID id,
      int sequenceNumber,
      UUID workspaceId,
      JsonNode destinationSnapshot,
      String status,
      Instant arrivedAt,
      Instant completedAt) {}

  public record CargoView(
      UUID id,
      UUID stopId,
      UUID batchId,
      BigDecimal transportWeightKg,
      String status,
      String batchCode) {}

  public record View(
      UUID id,
      UUID organizerCompanyId,
      UUID pickupSupplierCompanyId,
      UUID carrierCompanyId,
      String code,
      String selectionMethod,
      String status,
      Instant bidDeadline,
      JsonNode pickupSnapshot,
      Instant startedAt,
      Instant completedAt,
      List<StopView> stops,
      List<CargoView> cargo) {}

  public record Summary(
      UUID id,
      UUID organizerCompanyId,
      UUID pickupSupplierCompanyId,
      UUID carrierCompanyId,
      String code,
      String selectionMethod,
      String status,
      Instant bidDeadline,
      Instant createdAt,
      Instant startedAt,
      Instant completedAt) {}

  public record EventView(
      UUID id,
      UUID tripId,
      String eventType,
      UUID stopId,
      UUID areaId,
      String areaName,
      BigDecimal latitude,
      BigDecimal longitude,
      Instant occurredAt,
      Instant recordedAt,
      UUID sourceEventId,
      UUID actorUserId,
      String description) {}

  public record Deadline(@NotNull Instant bidDeadline) {}

  public record Invitation(
      @NotNull UUID transporterCompanyId,
      @NotNull @DecimalMin("1") @Digits(integer = 18, fraction = 0) BigDecimal offeredPrice,
      @NotNull Instant expiresAt) {}

  public record Bid(
      @NotNull @DecimalMin("1") @Digits(integer = 18, fraction = 0) BigDecimal tripPrice) {}

  public record Award(@NotNull UUID bidId) {}

  public record Revoke(
      @NotBlank @Size(max = 2000) String reason,
      @NotBlank @Pattern(regexp = "OPEN_DIRECT|OPEN_FOR_BIDDING|BIDDING_CLOSED") String reopenMode,
      Instant newBidDeadline) {}

  public record Assignment(@NotNull UUID vehicleId, @NotNull UUID driverMembershipId) {}

  public record Start(
      @DecimalMin("-90") @DecimalMax("90") @Digits(integer = 3, fraction = 6) BigDecimal latitude,
      @DecimalMin("-180") @DecimalMax("180") @Digits(integer = 3, fraction = 6)
          BigDecimal longitude) {}
}
