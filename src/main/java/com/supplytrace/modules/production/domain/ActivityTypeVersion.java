package com.supplytrace.modules.production.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

@Entity
@Table(name = "activity_type_versions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ActivityTypeVersion {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "activity_type_id")
  private UUID activityTypeId;

  @Column(name = "version_number")
  private int versionNumber;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "field_schema")
  private String fieldSchema;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "created_at")
  private Instant createdAt;

  public ActivityTypeVersion(UUID type, int number, JsonNode schema, UUID actor) {
    id = UUID.randomUUID();
    activityTypeId = type;
    versionNumber = number;
    fieldSchema = schema.toString();
    createdBy = actor;
    createdAt = Instant.now();
  }
}
