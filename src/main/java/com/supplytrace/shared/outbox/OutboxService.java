package com.supplytrace.shared.outbox;

import java.time.Instant;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class OutboxService {
  private final OutboxEventRepository events;
  private final ObjectMapper json;

  @Transactional(propagation = Propagation.MANDATORY)
  public void enqueue(
      String type, UUID aggregate, String topic, String eventType, Map<String, ?> payload) {
    UUID event = UUID.randomUUID();
    var envelope = new LinkedHashMap<String, Object>();
    envelope.put("eventId", event);
    envelope.put("eventType", eventType);
    envelope.put("schemaVersion", 1);
    envelope.put("aggregateType", type);
    envelope.put("aggregateId", aggregate);
    envelope.put("occurredAt", Instant.now().toString());
    envelope.put("data", payload);
    events.save(
        new OutboxEvent(
            event, type, aggregate, topic, eventType, json.writeValueAsString(envelope)));
  }
}
