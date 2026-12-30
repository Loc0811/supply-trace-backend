package com.supplytrace.modules.catalog.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "product_mappings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductMapping {
  @Id private UUID id;

  @Column(nullable = false, updatable = false)
  private UUID workspaceId;

  private UUID supplierProductId;
  private UUID workspaceProductId;

  @Enumerated(EnumType.STRING)
  private MappingStatus status;

  private UUID requestedBy;
  private Instant requestedAt;
  private UUID approvedBy;
  private Instant approvedAt;
  private String reviewNote;

  public ProductMapping(UUID workspace, UUID source, UUID actor) {
    id = UUID.randomUUID();
    workspaceId = workspace;
    supplierProductId = source;
    requestedBy = actor;
    requestedAt = Instant.now();
    status = MappingStatus.PENDING;
  }

  public void approve(UUID workspaceProductId, UUID actor, String note) {
    this.workspaceProductId = Objects.requireNonNull(workspaceProductId);
    status = MappingStatus.APPROVED;
    approvedBy = actor;
    approvedAt = Instant.now();
    reviewNote = note;
  }

  public void reject(String note) {
    status = MappingStatus.REJECTED;
    reviewNote = note;
  }

  public void disable(String note) {
    status = MappingStatus.DISABLED;
    reviewNote = note;
  }
}
