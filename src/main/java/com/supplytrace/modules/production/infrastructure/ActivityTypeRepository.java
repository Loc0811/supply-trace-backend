package com.supplytrace.modules.production.infrastructure;

import com.supplytrace.modules.production.domain.ActivityType;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ActivityTypeRepository extends JpaRepository<ActivityType, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from ActivityType e where e.id=:id")
  Optional<ActivityType> lock(@Param("id") UUID id);

  Page<ActivityType> findByCompanyId(UUID company, Pageable page);

  Optional<ActivityType> findByIdAndCompanyId(UUID id, UUID company);
}
