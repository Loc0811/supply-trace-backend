package com.supplytrace.modules.company.api;

import jakarta.validation.constraints.*;
import java.util.Set;
import java.util.UUID;

public final class CompanyDtos {
  private CompanyDtos() {}

  public record Create(@NotBlank @Size(max = 250) String name, @Size(max = 30) String taxCode) {
    public Create {
      if (name != null) name = name.trim();
      if (taxCode != null) {
        taxCode = taxCode.trim();
        if (taxCode.isBlank()) taxCode = null;
      }
    }
  }

  public record Update(@Size(min = 1, max = 250) String name, @Size(max = 30) String taxCode) {
    public Update {
      if (name != null) name = name.trim();
      if (taxCode != null) taxCode = taxCode.trim();
    }
  }

  public record Join(@Size(max = 2000) String message) {}

  public record ApproveJoinRequest(@Size(max = 100) Set<@NotNull UUID> roleIds) {}

  public record View(UUID id, String name, String taxCode, UUID ownerUserId, String status) {}

  public record RequestCreated(UUID id, String status) {}
}
