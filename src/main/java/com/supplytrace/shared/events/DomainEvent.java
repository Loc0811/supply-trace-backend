package com.supplytrace.shared.events;

import java.time.Instant;
import java.util.*;
import tools.jackson.databind.JsonNode;

public record DomainEvent(
    UUID id, String type, UUID aggregateId, Instant occurredAt, JsonNode data) {
  public UUID uuid(String key) {
    var n = data.get(key);
    return n == null || n.isNull() ? null : UUID.fromString(n.asString());
  }

  public String text(String key) {
    var n = data.get(key);
    return n == null || n.isNull() ? null : n.asString();
  }
}
