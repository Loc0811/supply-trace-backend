package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.domain.TransportInvitation;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface TransportInvitationRepository extends JpaRepository<TransportInvitation, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from TransportInvitation e where e.id=:id")
  Optional<TransportInvitation> lock(@Param("id") UUID id);

  Optional<TransportInvitation> findByIdAndTripId(UUID id, UUID trip);

  @Query(
      "select i.transporterCompanyId from TransportInvitation i where i.id=:id and i.tripId=:trip")
  Optional<UUID> company(@Param("id") UUID id, @Param("trip") UUID trip);

  @Query(
      "select i from TransportInvitation i where i.tripId=:trip and (:buyer=true or"
          + " i.transporterCompanyId=:company)")
  List<TransportInvitation> visible(
      @Param("trip") UUID trip, @Param("company") UUID company, @Param("buyer") boolean buyer);

  Page<TransportInvitation> findByTransporterCompanyId(UUID company, Pageable page);
}
