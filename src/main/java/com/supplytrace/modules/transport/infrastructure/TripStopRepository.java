package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.domain.TripStop;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface TripStopRepository extends JpaRepository<TripStop, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from TripStop e where e.id=:id")
  Optional<TripStop> lock(@Param("id") UUID id);

  List<TripStop> findByTripIdOrderBySequenceNumberAsc(UUID trip);

  Optional<TripStop> findByIdAndTripId(UUID id, UUID trip);
}
