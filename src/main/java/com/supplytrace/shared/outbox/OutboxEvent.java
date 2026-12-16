package com.supplytrace.shared.outbox;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "outbox_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OutboxEvent {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long seqId;

  private UUID eventId;
  private String aggregateType;
  private UUID aggregateId;
  private String topic;
  private String eventType;
  private int schemaVersion;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(columnDefinition = "jsonb")
  private String payload;

  private Instant occurredAt;
  private String status;
  private int attemptCount;
  private Instant availableAt;
  private Instant lockedUntil;
  private Instant publishedAt;
  private String lastErrorCode;

  public OutboxEvent(
      UUID event, String type, UUID aggregate, String topic, String eventType, String payload) {
    eventId = event;
    aggregateType = type;
    aggregateId = aggregate;
    this.topic = topic;
    this.eventType = eventType;
    this.payload = payload;
    schemaVersion = 1;
    occurredAt = Instant.now();
    availableAt = occurredAt;
    status = "PENDING";
  }
}
