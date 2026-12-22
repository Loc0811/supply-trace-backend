package com.supplytrace.modules.realtime.infrastructure;

import com.supplytrace.modules.realtime.application.*;
import com.supplytrace.shared.events.*;
import com.supplytrace.shared.exception.BusinessRuleException;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class NotificationConsumer {
  private final DomainEventReader reader;
  private final DomainDeadLetterService dead;
  private final NotificationService service;
  private final RealtimePublisher publisher;

  @KafkaListener(
      topics = "domain.events",
      groupId = "notification-worker",
      containerFactory = "domainEventKafkaListenerContainerFactory")
  public void consume(String payload, Acknowledgment ack) {
    DomainEvent e;
    try {
      e = reader.read(payload);
    } catch (BusinessRuleException ex) {
      dead.reject("notification-worker", payload);
      ack.acknowledge();
      return;
    }
    for (var delivery : service.handle(e))
      publisher.sendToUser(
          delivery.userId(),
          Map.of("type", "NOTIFICATION_CREATED", "notification", delivery.notification()));
    ack.acknowledge();
  }
}
