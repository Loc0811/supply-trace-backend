package com.supplytrace.modules.procurement.infrastructure;

import com.supplytrace.modules.procurement.domain.SupplyOrder;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SupplyOrderRepository extends JpaRepository<SupplyOrder, UUID> {
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select e from SupplyOrder e where e.id=:id")
  Optional<SupplyOrder> lock(@Param("id") UUID id);

  Optional<SupplyOrder> findByIdAndWorkspaceId(UUID id, UUID workspace);

  @Query("select e.workspaceId from SupplyOrder e where e.id=:id")
  Optional<UUID> workspaceId(@Param("id") UUID id);

  @Query(
      value =
"""
select o.* from supply_orders o where o.workspace_id=:workspace and (:buyer or (o.status<>'DRAFT' and (
(o.status in ('OPEN_FOR_BIDDING','BIDDING_CLOSED') and exists(select 1 from product_mappings m join supplier_products p on p.id=m.supplier_product_id where m.workspace_product_id=o.workspace_product_id and m.status='APPROVED' and p.company_id=:company and p.status='ACTIVE'))
or exists(select 1 from supply_bids b where b.order_id=o.id and b.supplier_company_id=:company)
or exists(select 1 from supply_invitations i where i.order_id=o.id and i.supplier_company_id=:company)
or exists(select 1 from supply_awards a where a.order_id=o.id and a.supplier_company_id=:company))))
""",
      countQuery =
"""
select count(*) from supply_orders o where o.workspace_id=:workspace and (:buyer or (o.status<>'DRAFT' and (
(o.status in ('OPEN_FOR_BIDDING','BIDDING_CLOSED') and exists(select 1 from product_mappings m join supplier_products p on p.id=m.supplier_product_id where m.workspace_product_id=o.workspace_product_id and m.status='APPROVED' and p.company_id=:company and p.status='ACTIVE'))
or exists(select 1 from supply_bids b where b.order_id=o.id and b.supplier_company_id=:company)
or exists(select 1 from supply_invitations i where i.order_id=o.id and i.supplier_company_id=:company)
or exists(select 1 from supply_awards a where a.order_id=o.id and a.supplier_company_id=:company))))
""",
      nativeQuery = true)
  Page<SupplyOrder> visible(
      @Param("workspace") UUID workspace,
      @Param("company") UUID company,
      @Param("buyer") boolean buyer,
      Pageable page);

  @Query(
      value =
"""
select exists(select 1 from supply_orders o where o.workspace_id=:workspace and o.id=:id and o.status<>'DRAFT' and (
(o.status in ('OPEN_FOR_BIDDING','BIDDING_CLOSED') and exists(select 1 from product_mappings m join supplier_products p on p.id=m.supplier_product_id where m.workspace_product_id=o.workspace_product_id and m.status='APPROVED' and p.company_id=:company and p.status='ACTIVE'))
or exists(select 1 from supply_bids b where b.order_id=o.id and b.supplier_company_id=:company)
or exists(select 1 from supply_invitations i where i.order_id=o.id and i.supplier_company_id=:company)
or exists(select 1 from supply_awards a where a.order_id=o.id and a.supplier_company_id=:company)))
""",
      nativeQuery = true)
  boolean supplierCanSee(
      @Param("workspace") UUID workspace, @Param("id") UUID id, @Param("company") UUID company);
}
