package com.supplytrace.modules.realtime.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification {
  @Id private UUID id;

  @Column(name = "user_id")
  private UUID userId;

  @Column(name = "source_event_id")
  private UUID sourceEventId;

  private String type;
  private String title;
  private String body;

  @Column(name = "target_type")
  private String targetType;

  @Column(name = "target_id")
  private UUID targetId;

  @Column(name = "created_at")
  private Instant createdAt;

  @Column(name = "read_at")
  private Instant readAt;

  public void read(Instant now) {
    if (readAt == null) readAt = now;
  }
}
