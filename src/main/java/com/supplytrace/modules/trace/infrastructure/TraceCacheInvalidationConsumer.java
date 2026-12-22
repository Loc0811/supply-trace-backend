package com.supplytrace.modules.trace.infrastructure;

import com.supplytrace.modules.trace.application.TraceCacheInvalidationService;
import com.supplytrace.shared.events.*;
import com.supplytrace.shared.exception.BusinessRuleException;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TraceCacheInvalidationConsumer {
  private final DomainEventReader reader;
  private final DomainDeadLetterService dead;
  private final TraceCacheInvalidationService service;

  @KafkaListener(
      topics = "domain.events",
      groupId = "trace-cache-invalidator",
      containerFactory = "domainEventKafkaListenerContainerFactory")
  public void consume(String payload, Acknowledgment ack) {
    DomainEvent event;
    try {
      event = reader.read(payload);
    } catch (BusinessRuleException ex) {
      dead.reject("trace-cache-invalidator", payload);
      ack.acknowledge();
      return;
    }
    service.handle(event);
    ack.acknowledge();
  }
}
