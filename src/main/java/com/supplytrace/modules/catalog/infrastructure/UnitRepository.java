package com.supplytrace.modules.catalog.infrastructure;

import com.supplytrace.modules.catalog.domain.Unit;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface UnitRepository extends JpaRepository<Unit, UUID> {
  @Lock(LockModeType.PESSIMISTIC_READ)
  @Query("select u from Unit u where u.id=:id")
  Optional<Unit> lockForUse(@Param("id") UUID id);

  Page<Unit> findByActiveTrue(Pageable page);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select u from Unit u where u.id=:id")
  Optional<Unit> lock(@Param("id") UUID id);
}
