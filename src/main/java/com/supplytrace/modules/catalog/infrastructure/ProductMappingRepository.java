package com.supplytrace.modules.catalog.infrastructure;

import com.supplytrace.modules.catalog.domain.ProductMapping;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ProductMappingRepository extends JpaRepository<ProductMapping, UUID> {
  @Query(
      value =
          "select s.company_id from product_mappings m join supplier_products s on"
              + " s.id=m.supplier_product_id join workspace_products p on"
              + " p.id=m.workspace_product_id where m.id=:mapping and p.workspace_id=:workspace",
      nativeQuery = true)
  Optional<UUID> sourceCompany(@Param("workspace") UUID workspace, @Param("mapping") UUID mapping);

  Optional<ProductMapping> findBySupplierProductIdAndWorkspaceProductId(
      UUID supplierProductId, UUID workspaceProductId);

  @Query(
      value =
          """
          select m.* from product_mappings m join supplier_products s on s.id=m.supplier_product_id
          join workspace_products p on p.id=m.workspace_product_id
          where p.workspace_id=:workspace and (:host or s.company_id=:company)
          """,
      countQuery =
          """
          select count(*) from product_mappings m join supplier_products s on s.id=m.supplier_product_id
          join workspace_products p on p.id=m.workspace_product_id
          where p.workspace_id=:workspace and (:host or s.company_id=:company)
          """,
      nativeQuery = true)
  Page<ProductMapping> visible(
      @Param("workspace") UUID workspace,
      @Param("company") UUID company,
      @Param("host") boolean host,
      Pageable page);
}
