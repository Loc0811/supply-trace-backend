package com.supplytrace.modules.production.infrastructure;

import com.supplytrace.modules.production.domain.ProductionJournalRevision;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ProductionJournalRevisionRepository
    extends JpaRepository<ProductionJournalRevision, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from ProductionJournalRevision e where e.id=:id")
  Optional<ProductionJournalRevision> lock(@Param("id") UUID id);

  Optional<ProductionJournalRevision> findFirstByJournalIdOrderByRevisionNumberDesc(UUID journal);

  Page<ProductionJournalRevision> findByJournalIdOrderByRevisionNumberDesc(
      UUID journalId, Pageable page);

  Optional<ProductionJournalRevision> findByJournalIdAndPublishedTrue(UUID journal);

  Optional<ProductionJournalRevision> findByIdAndJournalId(UUID id, UUID journal);
}
