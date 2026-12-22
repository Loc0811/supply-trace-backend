package com.supplytrace.modules.procurement.infrastructure;

import com.supplytrace.modules.procurement.domain.SupplyBidRevision;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SupplyBidRevisionRepository extends JpaRepository<SupplyBidRevision, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from SupplyBidRevision e where e.id=:id")
  Optional<SupplyBidRevision> lock(@Param("id") UUID id);

  Optional<SupplyBidRevision> findByBidIdAndCurrentTrue(UUID bid);

  List<SupplyBidRevision> findByBidIdOrderByRevisionNumberAsc(UUID bid);

  List<SupplyBidRevision> findByBidIdInOrderByRevisionNumberAsc(Collection<UUID> bids);
}
