package com.supplytrace.modules.receiving.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class ReceivingDtos {
  private ReceivingDtos() {}

  public record Confirm(
      @NotNull @DecimalMin("0") @Digits(integer = 15, fraction = 3) BigDecimal receivedQuantity,
      @Size(max = 10) Set<@NotNull UUID> podFileIds,
      @Size(max = 4000) String note) {}

  public record ReceiptView(
      UUID id,
      UUID batchId,
      UUID tripBatchId,
      UUID workspaceId,
      BigDecimal expectedQuantity,
      BigDecimal receivedQuantity,
      BigDecimal shortageQuantity,
      UUID unitId,
      UUID receivedBy,
      Instant receivedAt,
      String note,
      List<UUID> podFileIds) {}

  public record EntryView(
      UUID id,
      UUID workspaceProductId,
      UUID batchId,
      UUID receiptId,
      BigDecimal quantity,
      UUID unitId,
      Instant recordedAt) {}
}
