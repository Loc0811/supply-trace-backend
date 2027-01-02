package com.supplytrace.modules.catalog.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "workspace_products")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkspaceProduct {
  @Id private UUID id;
  private UUID workspaceId;
  private String code;
  private String name;
  private UUID unitId;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(columnDefinition = "jsonb")
  private String specification;

  @Column(name = "image_file_id")
  private UUID imageFileId;

  @Enumerated(EnumType.STRING)
  private CatalogStatus status;

  private Instant createdAt;
  private Instant updatedAt;
  @Version private Long version;

  public WorkspaceProduct(
      UUID workspace, String code, String name, UUID unit, String specification) {
    this(workspace, code, name, unit, specification, null);
  }

  public WorkspaceProduct(
      UUID workspace,
      String code,
      String name,
      UUID unit,
      String specification,
      UUID imageFileId) {
    id = UUID.randomUUID();
    workspaceId = workspace;
    this.code = code;
    this.name = name;
    unitId = unit;
    this.specification = specification;
    this.imageFileId = imageFileId;
    status = CatalogStatus.ACTIVE;
    createdAt = Instant.now();
    updatedAt = createdAt;
  }

  public void update(
      String code,
      String name,
      UUID unit,
      String specification,
      CatalogStatus status,
      boolean updateImage,
      UUID imageFileId) {
    if (code != null) this.code = code;
    if (name != null) this.name = name;
    if (unit != null) unitId = unit;
    if (specification != null) this.specification = specification;
    if (status != null) this.status = status;
    if (updateImage) this.imageFileId = imageFileId;
    updatedAt = Instant.now();
  }
}
