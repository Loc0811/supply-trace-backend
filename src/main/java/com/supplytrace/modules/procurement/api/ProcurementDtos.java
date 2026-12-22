package com.supplytrace.modules.procurement.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import tools.jackson.databind.JsonNode;

public final class ProcurementDtos {
  private ProcurementDtos() {}

  public record Create(
      @NotNull UUID workspaceProductId,
      @Size(max = 80) String code,
      @NotBlank @Pattern(regexp = "DIRECT|BIDDING") String selectionMethod,
      @NotBlank @Pattern(regexp = "SUPPLIER_ARRANGED|BUYER_PICKUP") String shippingResponsibility,
      @NotNull @DecimalMin("0.001") @Digits(integer = 15, fraction = 3)
          BigDecimal requestedQuantity,
      Instant bidDeadline,
      Instant deliveryDeadline) {}

  public record Update(
      UUID workspaceProductId,
      @Pattern(regexp = "DIRECT|BIDDING") String selectionMethod,
      @Pattern(regexp = "SUPPLIER_ARRANGED|BUYER_PICKUP") String shippingResponsibility,
      @DecimalMin("0.001") @Digits(integer = 15, fraction = 3) BigDecimal requestedQuantity,
      Instant bidDeadline,
      Instant deliveryDeadline) {}

  public record Deadline(@NotNull Instant bidDeadline, Instant deliveryDeadline) {}

  public record OrderView(
      UUID id,
      UUID workspaceId,
      UUID workspaceProductId,
      String code,
      String selectionMethod,
      String shippingResponsibility,
      BigDecimal requestedQuantity,
      UUID unitId,
      JsonNode productSnapshot,
      Instant bidDeadline,
      Instant biddingClosedAt,
      Instant deliveryDeadline,
      String status,
      Instant publishedAt,
      long version) {}

  public record Invite(
      @NotNull UUID supplierCompanyId,
      @NotNull UUID supplierProductId,
      @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal offeredUnitPrice,
      @NotNull Instant expiresAt) {}

  public record InvitationView(
      UUID id,
      UUID orderId,
      UUID supplierCompanyId,
      UUID supplierProductId,
      BigDecimal offeredUnitPrice,
      String status,
      Instant expiresAt,
      Instant respondedAt) {}

  public record BidInput(
      @NotNull UUID supplierProductId,
      @NotNull @DecimalMin("0.01") @Digits(integer = 16, fraction = 2) BigDecimal unitPrice) {}

  public record BidRevisionView(
      UUID id,
      int revisionNumber,
      BigDecimal unitPrice,
      boolean current,
      UUID submittedBy,
      Instant submittedAt) {}

  public record BidView(
      UUID id,
      UUID supplierCompanyId,
      UUID supplierProductId,
      String status,
      List<BidRevisionView> revisions) {}

  public record AwardInput(@NotNull UUID bidId) {}

  public record AwardView(
      UUID id,
      UUID orderId,
      UUID supplierCompanyId,
      UUID supplierProductId,
      UUID bidId,
      UUID bidRevisionId,
      UUID invitationId,
      BigDecimal unitPrice,
      String status,
      UUID selectedBy,
      Instant selectedAt,
      UUID batchId,
      UUID revokedBy,
      Instant revokedAt,
      String revocationReason) {}

  public record Revoke(
      @NotBlank @Size(max = 2000) String reason,
      @NotBlank @Pattern(regexp = "OPEN_DIRECT|OPEN_FOR_BIDDING|BIDDING_CLOSED") String reopenMode,
      Instant newBidDeadline,
      Instant newDeliveryDeadline) {}
}
