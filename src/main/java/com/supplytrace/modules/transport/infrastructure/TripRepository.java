package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.domain.Trip;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface TripRepository extends JpaRepository<Trip, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from Trip e where e.id=:id")
  Optional<Trip> lock(@Param("id") UUID id);

  Page<Trip> findByOrganizerCompanyId(UUID company, Pageable page);
}
