package com.supplytrace.modules.procurement.infrastructure;

import com.supplytrace.modules.procurement.domain.SupplyAward;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SupplyAwardRepository extends JpaRepository<SupplyAward, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from SupplyAward e where e.id=:id")
  Optional<SupplyAward> lock(@Param("id") UUID id);

  Optional<SupplyAward> findByOrderIdAndStatus(UUID order, String status);

  Optional<SupplyAward> findByIdAndOrderId(UUID id, UUID order);

  @Query(
      "select a from SupplyAward a where a.orderId=:order and (:buyer=true or"
          + " a.supplierCompanyId=:company)")
  Page<SupplyAward> visible(
      @Param("order") UUID order,
      @Param("company") UUID company,
      @Param("buyer") boolean buyer,
      Pageable page);
}
