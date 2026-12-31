package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.domain.TripCargo;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface TripCargoRepository extends JpaRepository<TripCargo, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from TripCargo e where e.id=:id")
  Optional<TripCargo> lock(@Param("id") UUID id);

  List<TripCargo> findByTripIdAndReleasedAtIsNull(UUID trip);

  List<TripCargo> findByStopIdAndReleasedAtIsNull(UUID stopId);

  boolean existsByStopIdAndReleasedAtIsNull(UUID stopId);

  boolean existsByStopId(UUID stopId);

  Optional<TripCargo> findByIdAndTripId(UUID id, UUID trip);

  Optional<TripCargo> findByBatchIdAndReleasedAtIsNull(UUID batch);
}
