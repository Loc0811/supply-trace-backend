package com.supplytrace.modules.receiving.infrastructure;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ReceivingOperations {
  private final JdbcTemplate jdbc;

  public void attach(UUID receipt, Set<UUID> files) {
    for (UUID file : new TreeSet<>(files))
      jdbc.update(
          "insert into goods_receipt_files(receipt_id,file_id) values (?,?)", receipt, file);
  }

  public List<UUID> files(UUID receipt) {
    return jdbc.queryForList(
        "select file_id from goods_receipt_files where receipt_id=? order by file_id",
        UUID.class,
        receipt);
  }

  public Map<UUID, List<UUID>> files(Collection<UUID> ids) {
    if (ids.isEmpty()) return Map.of();
    var rows =
        jdbc.queryForList(
            "select receipt_id,file_id from goods_receipt_files where receipt_id in ("
                + String.join(",", Collections.nCopies(ids.size(), "?"))
                + ") order by receipt_id,file_id",
            ids.toArray());
    Map<UUID, List<UUID>> result = new HashMap<>();
    for (var r : rows)
      result
          .computeIfAbsent((UUID) r.get("receipt_id"), k -> new ArrayList<>())
          .add((UUID) r.get("file_id"));
    return result;
  }

  public List<Map<String, Object>> summary(UUID workspace) {
    return jdbc.queryForList(
"""
select i.workspace_product_id,p.code product_code,p.name product_name,i.unit_id,u.code unit_code,u.name unit_name,sum(i.quantity) total_received_quantity from inventory_entries i join workspace_products p on p.id=i.workspace_product_id join units u on u.id=i.unit_id where i.workspace_id=? group by i.workspace_product_id,p.code,p.name,i.unit_id,u.code,u.name order by p.code,u.code
""",
        workspace);
  }
}
