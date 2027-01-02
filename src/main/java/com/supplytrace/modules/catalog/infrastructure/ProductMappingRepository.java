package com.supplytrace.modules.catalog.infrastructure;

import com.supplytrace.modules.catalog.api.ProductDtos.MappingView;
import com.supplytrace.modules.catalog.domain.ProductMapping;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface ProductMappingRepository extends JpaRepository<ProductMapping, UUID> {
  Optional<ProductMapping> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

  record WorkspaceStats(
      UUID workspaceId,
      String workspaceName,
      String ownerCompanyName,
      boolean hasPendingProposal,
      long approvedCount) {}

  @Query(
      value =
          """
          select w.id, w.name as workspace_name, c.name as owner_company_name,
                 count(m.id) filter (where m.status='PENDING' and m.workspace_product_id is null) > 0,
                 count(m.id) filter (where m.status='APPROVED')
          from workspace_companies wc
          join workspaces w on w.id=wc.workspace_id and w.status='ACTIVE'
          join companies c on c.id=w.owner_company_id
          left join product_mappings m on m.workspace_id=w.id and m.supplier_product_id=:source
            and m.status in ('PENDING','APPROVED')
          where wc.company_id=:company and wc.status='ACTIVE' and wc.left_at is null
          group by w.id, w.name, c.name
          order by w.name, w.id
          """,
      nativeQuery = true)
  List<WorkspaceStats> mappingWorkspaces(
      @Param("company") UUID company, @Param("source") UUID source);

  @Query(
      value =
          """
          select s.company_id from product_mappings m
          join supplier_products s on s.id=m.supplier_product_id
          where m.id=:mapping and m.workspace_id=:workspace
          """,
      nativeQuery = true)
  Optional<UUID> sourceCompany(@Param("workspace") UUID workspace, @Param("mapping") UUID mapping);

  @Query(
      value =
          """
          select exists(select 1 from product_mappings
            where workspace_id in (:workspaces) and supplier_product_id=:source
              and status in ('PENDING','APPROVED'))
          """,
      nativeQuery = true)
  boolean activeOrPendingInWorkspaces(
      @Param("workspaces") Collection<UUID> workspaces, @Param("source") UUID source);

  @Query(
      value =
          """
          select exists(select 1 from product_mappings m
            join supplier_products s on s.id=m.supplier_product_id
            where m.workspace_id=:workspace and m.workspace_product_id=:target
              and s.company_id=:supplierCompany and m.status='APPROVED' and m.id<>:mapping)
          """,
      nativeQuery = true)
  boolean companyTargetApprovedExists(
      @Param("workspace") UUID workspace,
      @Param("supplierCompany") UUID supplierCompany,
      @Param("target") UUID target,
      @Param("mapping") UUID mapping);

  @Query(
      value =
          """
          select exists(select 1 from product_mappings
            where supplier_product_id=:source and workspace_product_id=:target
              and status in ('PENDING','APPROVED') and id<>:mapping)
          """,
      nativeQuery = true)
  boolean activePairExists(
      @Param("source") UUID source, @Param("target") UUID target, @Param("mapping") UUID mapping);

  // Column order matches the MappingView record constructor for both list and write responses.
  String MAPPING_VIEW =
      """
      select m.id, m.supplier_product_id, m.workspace_product_id, m.status,
             m.requested_by, m.requested_at, m.approved_by, m.approved_at, m.review_note,
             m.workspace_id, s.company_id as supplier_company_id, c.name as supplier_company_name,
             s.code as supplier_product_code, s.name as supplier_product_name,
             s.description as supplier_product_description, s.status as supplier_product_status,
             p.code as workspace_product_code, p.name as workspace_product_name,
             p.status as workspace_product_status, u.id as unit_id, u.code as unit_code,
             u.name as unit_name
      from product_mappings m
      join supplier_products s on s.id=m.supplier_product_id
      join companies c on c.id=s.company_id
      left join workspace_products p on p.id=m.workspace_product_id
      left join units u on u.id=p.unit_id
      """;

  @Query(
      value = MAPPING_VIEW + " where m.workspace_id=:workspace and m.id=:mapping",
      nativeQuery = true)
  Optional<MappingView> view(@Param("workspace") UUID workspace, @Param("mapping") UUID mapping);

  @Query(value = MAPPING_VIEW + " where m.id in (:ids) order by m.workspace_id", nativeQuery = true)
  List<MappingView> views(@Param("ids") Collection<UUID> ids);

  @Query(
      value =
          MAPPING_VIEW
              + " where m.workspace_id=:workspace and (:host or s.company_id=:company)"
              + " and (cast(:status as text) is null or m.status=cast(:status as text))"
              + " and (cast(:workspaceProductId as uuid) is null or"
              + " m.workspace_product_id=cast(:workspaceProductId as uuid))"
              + " order by m.requested_at desc, m.id desc",
      countQuery =
          """
          select count(*) from product_mappings m join supplier_products s on s.id=m.supplier_product_id
          where m.workspace_id=:workspace and (:host or s.company_id=:company)
            and (cast(:status as text) is null or m.status=cast(:status as text))
            and (cast(:workspaceProductId as uuid) is null or m.workspace_product_id=cast(:workspaceProductId as uuid))
          """,
      nativeQuery = true)
  Page<MappingView> visible(
      @Param("workspace") UUID workspace,
      @Param("company") UUID company,
      @Param("host") boolean host,
      @Param("status") String status,
      @Param("workspaceProductId") UUID workspaceProductId,
      Pageable page);
}
