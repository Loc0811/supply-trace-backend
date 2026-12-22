package com.supplytrace.modules.production.infrastructure;

import com.supplytrace.modules.production.domain.ActivityTypeVersion;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ActivityTypeVersionRepository extends JpaRepository<ActivityTypeVersion, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from ActivityTypeVersion e where e.id=:id")
  Optional<ActivityTypeVersion> lock(@Param("id") UUID id);

  Page<ActivityTypeVersion> findByActivityTypeId(UUID type, Pageable page);

  Optional<ActivityTypeVersion> findFirstByActivityTypeIdOrderByVersionNumberDesc(UUID type);
}
