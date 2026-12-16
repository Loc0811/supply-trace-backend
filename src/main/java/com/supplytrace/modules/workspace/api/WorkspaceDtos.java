package com.supplytrace.modules.workspace.api;

import jakarta.validation.constraints.*;
import java.util.*;

public final class WorkspaceDtos {
  private WorkspaceDtos() {}

  public record Create(
      @NotBlank @Size(max = 200) String name, @Size(max = 4000) String description) {
    public Create {
      if (name != null) name = name.trim();
    }
  }

  public record Update(
      @Size(min = 1, max = 200) String name, @Size(max = 4000) String description) {
    public Update {
      if (name != null) name = name.trim();
    }
  }

  public record Join(@Size(max = 2000) String message) {}

  public record AssignMember(@NotNull UUID companyMembershipId) {}

  public record Permissions(
      @NotNull @Size(max = 100) Set<@NotBlank @Size(max = 120) String> permissions) {}

  public record View(
      UUID id, UUID ownerCompanyId, String name, String description, String status) {}

  public record Created(UUID id, String status) {}
}
