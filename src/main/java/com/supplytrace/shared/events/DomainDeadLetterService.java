package com.supplytrace.shared.events;

import com.supplytrace.shared.outbox.OutboxService;
import java.nio.charset.StandardCharsets;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DomainDeadLetterService {
  private final ProcessedEventStore processed;
  private final OutboxService outbox;

  @Transactional
  public void reject(String consumer, String value) {
    UUID fingerprint = UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
    if (processed.claim(consumer + ":invalid", fingerprint))
      outbox.enqueue(
          "INVALID_DOMAIN_EVENT",
          fingerprint,
          "domain.events.dlt",
          "INVALID_DOMAIN_EVENT",
          Map.of("consumer", consumer, "fingerprint", fingerprint));
  }
}
