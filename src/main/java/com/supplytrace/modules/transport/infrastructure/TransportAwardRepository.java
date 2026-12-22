package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.domain.TransportAward;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface TransportAwardRepository extends JpaRepository<TransportAward, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from TransportAward e where e.id=:id")
  Optional<TransportAward> lock(@Param("id") UUID id);

  Optional<TransportAward> findByIdAndTripId(UUID id, UUID trip);

  List<TransportAward> findByTripId(UUID trip);
}
