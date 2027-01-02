package com.supplytrace.modules.batch.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class BatchDtos {
  private BatchDtos() {}

  public record Preparation(
      UUID productionCycleId,
      @DecimalMin("0.001") @Digits(integer = 15, fraction = 3) BigDecimal preparedQuantity) {}

  public record Certificates(@NotNull @Size(max = 50) Set<@NotNull UUID> certificateRevisionIds) {}

  public record View(
      UUID id,
      UUID orderId,
      UUID awardId,
      UUID supplierCompanyId,
      UUID supplierProductId,
      UUID productionCycleId,
      String code,
      BigDecimal preparedQuantity,
      UUID unitId,
      String status,
      Instant readyAt,
      Instant cancelledAt,
      long version,
      List<UUID> certificateRevisionIds,
      String shippingResponsibility) {}
}
