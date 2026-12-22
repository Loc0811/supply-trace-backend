package com.supplytrace.modules.production.domain;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import lombok.*;

@Entity
@Table(name = "production_journals")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductionJournal {
  @Id
  @Column(name = "id")
  private UUID id;

  @Column(name = "production_cycle_id")
  private UUID productionCycleId;

  @Column(name = "created_by")
  private UUID createdBy;

  @Column(name = "created_at")
  private Instant createdAt;

  public ProductionJournal(UUID cycle, UUID actor) {
    id = UUID.randomUUID();
    productionCycleId = cycle;
    createdBy = actor;
    createdAt = Instant.now();
  }
}
