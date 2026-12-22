package com.supplytrace.modules.production.infrastructure;

import com.supplytrace.modules.production.domain.ProductionCycle;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ProductionCycleRepository extends JpaRepository<ProductionCycle, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from ProductionCycle e where e.id=:id")
  Optional<ProductionCycle> lock(@Param("id") UUID id);

  @Lock(LockModeType.PESSIMISTIC_READ)
  @Query("select e from ProductionCycle e where e.id=:id")
  Optional<ProductionCycle> lockForReference(@Param("id") UUID id);

  Page<ProductionCycle> findByCompanyId(UUID company, Pageable page);

  Optional<ProductionCycle> findByIdAndCompanyId(UUID id, UUID company);
}
