package com.supplytrace.modules.production.infrastructure;

import com.supplytrace.modules.production.domain.ProductionJournal;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ProductionJournalRepository extends JpaRepository<ProductionJournal, UUID> {
  @Query("select e.productionCycleId from ProductionJournal e where e.id=:id")
  Optional<UUID> cycleId(@Param("id") UUID id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from ProductionJournal e where e.id=:id")
  Optional<ProductionJournal> lock(@Param("id") UUID id);

  Page<ProductionJournal> findByProductionCycleId(UUID cycle, Pageable page);
}
