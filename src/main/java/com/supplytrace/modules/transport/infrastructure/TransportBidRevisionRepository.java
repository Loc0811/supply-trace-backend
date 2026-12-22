package com.supplytrace.modules.transport.infrastructure;

import com.supplytrace.modules.transport.domain.TransportBidRevision;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface TransportBidRevisionRepository extends JpaRepository<TransportBidRevision, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from TransportBidRevision e where e.id=:id")
  Optional<TransportBidRevision> lock(@Param("id") UUID id);

  Optional<TransportBidRevision> findByBidIdAndCurrentTrue(UUID bid);

  List<TransportBidRevision> findByBidIdInOrderByRevisionNumberAsc(Collection<UUID> bids);
}
