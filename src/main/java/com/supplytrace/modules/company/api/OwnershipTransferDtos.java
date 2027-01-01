package com.supplytrace.modules.company.api;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public final class OwnershipTransferDtos {
  private OwnershipTransferDtos() {}

  public record Create(@NotNull UUID toUserId) {}

  public record View(
      UUID id,
      UUID companyId,
      UUID fromUserId,
      String fromUserName,
      UUID toUserId,
      String toUserName,
      String status,
      Instant createdAt,
      Instant expiresAt,
      Instant resolvedAt) {}
}
