package com.supplytrace.modules.access.api;

import com.supplytrace.modules.access.domain.RoleStatus;
import jakarta.validation.constraints.*;
import java.util.*;

public final class RoleDtos {
  private RoleDtos() {}

  public record Create(@NotBlank @Size(max = 150) String name) {
    public Create {
      if (name != null) name = name.trim();
    }
  }

  public record Update(@Size(min = 1, max = 150) String name, RoleStatus status) {
    public Update {
      if (name != null) name = name.trim();
    }
  }

  public record Permissions(
      @NotNull @Size(max = 100) Set<@NotBlank @Size(max = 120) String> permissions) {}

  public record Assignment(@NotNull @Size(max = 100) Set<UUID> roleIds) {}

  public record View(
      UUID id, String name, String status, boolean systemDefault, Set<String> permissions) {}
}
