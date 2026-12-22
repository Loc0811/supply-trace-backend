package com.supplytrace.modules.production.infrastructure;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ProductionUsageRepository {
  private final JdbcTemplate jdbc;

  public boolean hasLinkedBatches(UUID cycle) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from batches where production_cycle_id=? and"
                + " status<>'CANCELLED')",
            Boolean.class,
            cycle));
  }
}
