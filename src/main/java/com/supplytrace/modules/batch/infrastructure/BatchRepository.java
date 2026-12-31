package com.supplytrace.modules.batch.infrastructure;

import com.supplytrace.modules.batch.domain.Batch;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface BatchRepository extends JpaRepository<Batch, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from Batch e where e.id=:id")
  Optional<Batch> lock(@Param("id") UUID id);

  Optional<Batch> findByAwardId(UUID award);

  List<Batch> findByAwardIdIn(Collection<UUID> awards);

  @Query(
      value =
          "select b.* from batches b join supply_orders o on o.id=b.order_id where b.id=:id and"
              + " o.workspace_id=:workspace",
      nativeQuery = true)
  Optional<Batch> inWorkspace(@Param("id") UUID id, @Param("workspace") UUID workspace);

  Optional<Batch> findByIdAndSupplierCompanyId(UUID id, UUID company);

  Page<Batch> findBySupplierCompanyId(UUID company, Pageable page);

  @Query(
      value =
          "select b.* from batches b join supply_orders o on o.id=b.order_id where"
              + " o.workspace_id=:workspace order by b.created_at desc, b.id desc",
      countQuery =
          "select count(*) from batches b join supply_orders o on o.id=b.order_id where"
              + " o.workspace_id=:workspace",
      nativeQuery = true)
  Page<Batch> byWorkspace(@Param("workspace") UUID workspace, Pageable page);

  @Query("select b.orderId from Batch b where b.id=:id and b.supplierCompanyId=:company")
  Optional<UUID> scopedOrderId(@Param("id") UUID id, @Param("company") UUID company);

  @Query("select b.id from Batch b where b.awardId=:award")
  Optional<UUID> idForAward(@Param("award") UUID award);
}
