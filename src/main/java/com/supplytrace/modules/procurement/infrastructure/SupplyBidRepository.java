package com.supplytrace.modules.procurement.infrastructure;

import com.supplytrace.modules.procurement.domain.SupplyBid;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SupplyBidRepository extends JpaRepository<SupplyBid, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from SupplyBid e where e.id=:id")
  Optional<SupplyBid> lock(@Param("id") UUID id);

  Optional<SupplyBid> findByOrderIdAndSupplierCompanyId(UUID order, UUID company);

  Optional<SupplyBid> findByIdAndOrderId(UUID id, UUID order);

  @Query("select b.supplierCompanyId from SupplyBid b where b.id=:id and b.orderId=:order")
  Optional<UUID> supplierCompany(@Param("id") UUID id, @Param("order") UUID order);

  List<SupplyBid> findByOrderId(UUID order);

  @Query(
      "select b from SupplyBid b where b.orderId=:order and (:buyer=true or"
          + " b.supplierCompanyId=:company)")
  Page<SupplyBid> visible(
      @Param("order") UUID order,
      @Param("company") UUID company,
      @Param("buyer") boolean buyer,
      Pageable page);
}
