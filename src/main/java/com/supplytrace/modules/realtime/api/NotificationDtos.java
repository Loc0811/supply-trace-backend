package com.supplytrace.modules.realtime.api;

import java.time.Instant;
import java.util.*;

public final class NotificationDtos {
  private NotificationDtos() {}

  public record View(
      UUID id,
      UUID sourceEventId,
      String type,
      String title,
      String body,
      String targetType,
      UUID targetId,
      Instant createdAt,
      Instant readAt) {}

  public record Delivery(UUID userId, View notification) {}

  public record Feed(List<View> items, String nextCursor, boolean hasMore) {}
}
