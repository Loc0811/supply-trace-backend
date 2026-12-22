package com.supplytrace.modules.procurement.infrastructure;

import com.supplytrace.modules.procurement.domain.SupplyInvitation;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SupplyInvitationRepository extends JpaRepository<SupplyInvitation, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from SupplyInvitation e where e.id=:id")
  Optional<SupplyInvitation> lock(@Param("id") UUID id);

  Optional<SupplyInvitation> findByIdAndOrderId(UUID id, UUID order);

  @Query(
      "select i from SupplyInvitation i where i.orderId=:order and (:buyer=true or"
          + " i.supplierCompanyId=:company)")
  Page<SupplyInvitation> visible(
      @Param("order") UUID order,
      @Param("company") UUID company,
      @Param("buyer") boolean buyer,
      Pageable page);
}
