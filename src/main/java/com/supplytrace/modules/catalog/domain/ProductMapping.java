package com.supplytrace.modules.catalog.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "product_mappings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductMapping {
  @Id private UUID id;
  private UUID supplierProductId;
  private UUID workspaceProductId;

  @Enumerated(EnumType.STRING)
  private MappingStatus status;

  private UUID requestedBy;
  private Instant requestedAt;
  private UUID approvedBy;
  private Instant approvedAt;
  private String reviewNote;

  public ProductMapping(UUID source, UUID target, UUID actor) {
    id = UUID.randomUUID();
    supplierProductId = source;
    workspaceProductId = target;
    requestAgain(actor);
  }

  public void requestAgain(UUID actor) {
    requestedBy = actor;
    requestedAt = Instant.now();
    status = MappingStatus.PENDING;
    approvedBy = null;
    approvedAt = null;
    reviewNote = null;
  }

  public void review(MappingStatus status, UUID actor, String note) {
    this.status = status;
    reviewNote = note;
    if (status == MappingStatus.APPROVED) {
      approvedBy = actor;
      approvedAt = Instant.now();
    }
  }
}
