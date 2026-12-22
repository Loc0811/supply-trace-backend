package com.supplytrace.modules.catalog.api;

import com.supplytrace.modules.catalog.domain.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;

public final class CatalogDtos {
  private CatalogDtos() {}

  public record UnitCreate(
      @NotBlank @Size(max = 30) String code,
      @NotBlank @Size(max = 100) String name,
      boolean allowsFraction) {
    public UnitCreate {
      if (code != null) code = code.trim().toUpperCase(Locale.ROOT);
      if (name != null) name = name.trim();
    }
  }

  public record UnitUpdate(
      @Size(min = 1, max = 30) String code,
      @Size(min = 1, max = 100) String name,
      Boolean allowsFraction,
      Boolean active) {
    public UnitUpdate {
      if (code != null) code = code.trim().toUpperCase(Locale.ROOT);
      if (name != null) name = name.trim();
    }
  }

  public record UnitView(
      UUID id, String code, String name, boolean allowsFraction, boolean active) {
    public static UnitView from(Unit u) {
      return new UnitView(u.getId(), u.getCode(), u.getName(), u.isAllowsFraction(), u.isActive());
    }
  }

  public record LocationCreate(
      UUID workspaceId,
      @NotBlank @Size(max = 150) String name,
      @NotBlank @Size(max = 2000) String address,
      @Digits(integer = 3, fraction = 6) BigDecimal latitude,
      @Digits(integer = 3, fraction = 6) BigDecimal longitude) {}

  public record LocationUpdate(
      UUID workspaceId,
      @Size(min = 1, max = 150) String name,
      @Size(min = 1, max = 2000) String address,
      @Digits(integer = 3, fraction = 6) BigDecimal latitude,
      @Digits(integer = 3, fraction = 6) BigDecimal longitude,
      CatalogStatus status,
      Boolean clearCoordinates) {}

  public record LocationView(
      UUID id,
      UUID companyId,
      UUID workspaceId,
      String name,
      String address,
      BigDecimal latitude,
      BigDecimal longitude,
      String status) {
    public static LocationView from(Location l) {
      return new LocationView(
          l.getId(),
          l.getCompanyId(),
          l.getWorkspaceId(),
          l.getName(),
          l.getAddress(),
          l.getLatitude(),
          l.getLongitude(),
          l.getStatus().name());
    }
  }
}
