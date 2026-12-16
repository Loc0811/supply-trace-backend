package com.supplytrace.shared.audit;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "audit_logs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AuditLog {
  @Id private UUID id;
  private UUID actorUserId;
  private UUID companyId;
  private UUID workspaceId;
  private String action;
  private String entityType;
  private UUID entityId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(columnDefinition = "jsonb")
  private String details;

  private String correlationId;
  private Instant occurredAt;

  public AuditLog(
      UUID actor,
      UUID company,
      UUID workspace,
      String action,
      String type,
      UUID entity,
      String details,
      String correlation) {
    id = UUID.randomUUID();
    actorUserId = actor;
    companyId = company;
    workspaceId = workspace;
    this.action = action;
    entityType = type;
    entityId = entity;
    this.details = details;
    correlationId = correlation;
    occurredAt = Instant.now();
  }
}
