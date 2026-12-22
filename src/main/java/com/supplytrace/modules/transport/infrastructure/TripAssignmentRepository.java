package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.domain.TripAssignment;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface TripAssignmentRepository extends JpaRepository<TripAssignment, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from TripAssignment e where e.id=:id")
  Optional<TripAssignment> lock(@Param("id") UUID id);

  Optional<TripAssignment> findByTripIdAndEndedAtIsNull(UUID trip);

  List<TripAssignment> findByTripIdOrderByAssignedAtAsc(UUID trip);
}
