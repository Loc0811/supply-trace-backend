package com.supplytrace.modules.transport.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;

public final class VehicleDtos {
  private VehicleDtos() {}

  public record Create(
      @NotBlank @Size(max = 30) String plateNumber,
      @DecimalMin("0.001") @Digits(integer = 15, fraction = 3) BigDecimal capacityKg) {}

  public record Update(
      @Size(min = 1, max = 30) String plateNumber,
      @DecimalMin("0.001") @Digits(integer = 15, fraction = 3) BigDecimal capacityKg,
      @Pattern(regexp = "ACTIVE|INACTIVE|MAINTENANCE") String status) {}

  public record View(
      UUID id, UUID companyId, String plateNumber, BigDecimal capacityKg, String status) {}
}
