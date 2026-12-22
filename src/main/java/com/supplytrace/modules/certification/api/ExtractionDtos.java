package com.supplytrace.modules.certification.api;

import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import tools.jackson.databind.JsonNode;

public final class ExtractionDtos {
  private ExtractionDtos() {}

  public record Request(@NotNull UUID fileId) {}

  public record JobView(
      UUID jobId,
      UUID fileId,
      String status,
      JsonNode result,
      String errorCode,
      int attemptCount,
      Instant createdAt,
      Instant completedAt) {}
}
