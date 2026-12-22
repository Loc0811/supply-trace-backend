package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.domain.Vehicle;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from Vehicle e where e.id=:id")
  Optional<Vehicle> lock(@Param("id") UUID id);

  Page<Vehicle> findByCompanyId(UUID company, Pageable page);

  @Query(
      value =
          "select exists(select 1 from trip_assignments a join trips t on t.id=a.trip_id where"
              + " a.vehicle_id=:id and a.ended_at is null and t.status='IN_TRANSIT')",
      nativeQuery = true)
  boolean inTransit(@Param("id") UUID id);
}
