package com.supplytrace.shared.idempotency;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "idempotency_requests")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IdempotencyRequest {
  @Id private UUID id;
  private UUID userId;
  private String operation;
  private String idempotencyKey;
  private String requestHash;
  private String status;
  private Integer responseStatus;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(columnDefinition = "jsonb")
  private String responseBody;

  private Instant createdAt;
  private Instant expiresAt;

  public IdempotencyRequest(UUID user, String operation, String key, String hash) {
    id = UUID.randomUUID();
    userId = user;
    this.operation = operation;
    idempotencyKey = key;
    requestHash = hash;
    status = "PROCESSING";
    createdAt = Instant.now();
    expiresAt = createdAt.plusSeconds(86400);
  }

  public void complete(int status, String body) {
    responseStatus = status;
    responseBody = body;
    this.status = "COMPLETED";
  }
}
