package com.supplytrace.shared.events;

import com.supplytrace.shared.exception.BusinessRuleException;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class DomainEventReader {
  private final ObjectMapper json;

  public DomainEvent read(String value) {
    try {
      var n = json.readTree(value);
      String type = n.path("eventType").asString("");
      if (!type.matches("[A-Z][A-Z0-9_]{2,119}")
          || n.path("schemaVersion").asInt() != 1
          || !n.path("data").isObject()) throw new IllegalArgumentException();
      return new DomainEvent(
          UUID.fromString(n.path("eventId").asString()),
          type,
          UUID.fromString(n.path("aggregateId").asString()),
          Instant.parse(n.path("occurredAt").asString()),
          n.get("data"));
    } catch (RuntimeException ex) {
      throw new BusinessRuleException("Invalid domain event envelope.");
    }
  }
}
