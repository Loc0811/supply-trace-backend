package com.supplytrace.modules.realtime.infrastructure;

import com.supplytrace.shared.events.*;
import com.supplytrace.shared.exception.BusinessRuleException;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RealtimeDomainConsumer {
  private final DomainEventReader reader;
  private final DomainDeadLetterService dead;
  private final RealtimeEventBridge bridge;

  @KafkaListener(
      topics = "domain.events",
      groupId = "realtime-event-bridge",
      containerFactory = "domainEventKafkaListenerContainerFactory")
  public void consume(String payload, Acknowledgment ack) {
    DomainEvent e;
    try {
      e = reader.read(payload);
    } catch (BusinessRuleException ex) {
      dead.reject("realtime-event-bridge", payload);
      ack.acknowledge();
      return;
    }
    bridge.handle(e);
    ack.acknowledge();
  }
}
