package com.supplytrace.modules.catalog.infrastructure;

import com.supplytrace.shared.exception.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CatalogProcurementRepository {
  private final JdbcTemplate jdbc;

  public Map<String, Object> product(UUID workspace, UUID id) {
    if (jdbc.queryForList(
            "select id from workspaces where id=? and status='ACTIVE' for share", workspace)
        .isEmpty()) throw new ResourceNotFoundException("Workspace is inactive.");
    var rows =
        jdbc.queryForList(
            "select p.id,p.code,p.name,p.specification::text,p.unit_id,u.code unit_code from"
                + " workspace_products p join units u on u.id=p.unit_id where p.id=? and"
                + " p.workspace_id=? and p.status='ACTIVE' and u.is_active for share of p,u",
            id,
            workspace);
    if (rows.isEmpty())
      throw new ResourceNotFoundException("Active workspace product/unit was not found.");
    return rows.getFirst();
  }

  /**
   * Validation read model across tenant/catalog metadata. Caller has already locked the supply
   * order.
   */
  public void requireEligible(UUID workspace, UUID company, UUID source, UUID target) {
    if (jdbc.queryForList(
            "select id from companies where id=? and status='ACTIVE' for share", company)
        .isEmpty()) throw new BusinessRuleException("Supplier company is inactive.");
    if (jdbc.queryForList(
            "select id from workspaces where id=? and status='ACTIVE' for share", workspace)
        .isEmpty()) throw new ResourceNotFoundException("Workspace is inactive.");
    var rows =
        jdbc.queryForList(
"""
select s.id from supplier_products s join companies c on c.id=s.company_id and c.status='ACTIVE'
join workspace_companies wc on wc.company_id=c.id and wc.workspace_id=? and wc.status='ACTIVE' and wc.left_at is null
join workspaces w on w.id=wc.workspace_id and w.status='ACTIVE'
join product_mappings m on m.supplier_product_id=s.id and m.status='APPROVED'
join workspace_products p on p.id=m.workspace_product_id and p.workspace_id=w.id and p.status='ACTIVE'
join company_bundles cb on cb.company_id=c.id and cb.disabled_at is null
join permission_bundles b on b.id=cb.bundle_id and b.code='SUPPLY' and b.status='ACTIVE'
where s.id=? and s.company_id=? and s.status='ACTIVE' and p.id=?

""",
            workspace,
            source,
            company,
            target);
    if (rows.isEmpty())
      throw new BusinessRuleException(
          "Supplier must be active, participating with SUPPLY, and have an approved active product"
              + " mapping.");
  }
}
