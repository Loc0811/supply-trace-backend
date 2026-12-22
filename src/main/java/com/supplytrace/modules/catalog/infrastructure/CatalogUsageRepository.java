package com.supplytrace.modules.catalog.infrastructure;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CatalogUsageRepository {
  private final JdbcTemplate jdbc;

  public boolean unitUsed(UUID id) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            """
            select exists(select 1 from workspace_products where unit_id=?)
            or exists(select 1 from supply_orders where unit_id=?)
            or exists(select 1 from batches where unit_id=?)
            or exists(select 1 from goods_receipts where unit_id=?)
            or exists(select 1 from inventory_entries where unit_id=?)
            """,
            Boolean.class,
            id,
            id,
            id,
            id,
            id));
  }

  public boolean productOrdered(UUID product) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from supply_orders where workspace_product_id=?)",
            Boolean.class,
            product));
  }
}
