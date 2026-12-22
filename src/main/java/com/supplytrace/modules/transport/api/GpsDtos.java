package com.supplytrace.modules.transport.api;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public final class GpsDtos {
  private GpsDtos() {}

  public record Sample(
      @NotNull UUID sampleId,
      @NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal latitude,
      @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal longitude,
      @NotNull @DecimalMin("0") BigDecimal accuracyMeters,
      @NotNull Instant occurredAt) {}

  public record Envelope(
      UUID tripId,
      UUID assignmentId,
      UUID driverMembershipId,
      Instant acceptedAt,
      List<Sample> samples) {}

  public record Accepted(UUID tripId, int acceptedSamples) {}
}
