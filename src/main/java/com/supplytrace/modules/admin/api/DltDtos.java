package com.supplytrace.modules.admin.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;

public final class DltDtos {
  private DltDtos() {}

  public record RecordRef(@NotNull @Min(0) Integer partition, @NotNull @Min(0) Long offset) {}

  public record ReplayRequest(@NotEmpty @Size(max = 20) List<@NotNull @Valid RecordRef> records) {}

  public record RecordView(
      String topic,
      int partition,
      long offset,
      String key,
      long timestamp,
      Map<String, List<String>> headers,
      String payloadPreview) {}

  public record ReplayResult(
      String topic, String targetTopic, int replayedCount, int skippedCount) {}
}
