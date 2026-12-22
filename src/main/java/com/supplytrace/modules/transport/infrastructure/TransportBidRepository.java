package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.domain.TransportBid;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface TransportBidRepository extends JpaRepository<TransportBid, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from TransportBid e where e.id=:id")
  Optional<TransportBid> lock(@Param("id") UUID id);

  Optional<TransportBid> findByIdAndTripId(UUID id, UUID trip);

  Optional<TransportBid> findByTripIdAndTransporterCompanyId(UUID trip, UUID company);

  List<TransportBid> findByTripId(UUID trip);

  @Query("select b.transporterCompanyId from TransportBid b where b.id=:id and b.tripId=:trip")
  Optional<UUID> company(@Param("id") UUID id, @Param("trip") UUID trip);
}
