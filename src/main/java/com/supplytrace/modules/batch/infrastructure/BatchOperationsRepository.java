package com.supplytrace.modules.batch.infrastructure;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class BatchOperationsRepository {
  private final JdbcTemplate jdbc;

  public boolean allocated(UUID batch) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from trip_batches where batch_id=? and released_at is null)",
            Boolean.class,
            batch));
  }

  public List<UUID> certificates(UUID batch) {
    return jdbc.query(
        "select certificate_revision_id from batch_certificates where batch_id=? order by"
            + " certificate_revision_id",
        (r, n) -> r.getObject(1, UUID.class),
        batch);
  }

  public Map<UUID, List<UUID>> certificatesByBatches(Collection<UUID> batches) {
    if (batches.isEmpty()) return Map.of();
    String placeholders = String.join(",", Collections.nCopies(batches.size(), "?"));
    var rows =
        jdbc.queryForList(
            "select batch_id,certificate_revision_id from batch_certificates where batch_id in ("
                + placeholders
                + ") order by batch_id,certificate_revision_id",
            batches.toArray());
    Map<UUID, List<UUID>> result = new HashMap<>();
    for (var row : rows)
      result
          .computeIfAbsent((UUID) row.get("batch_id"), id -> new ArrayList<>())
          .add((UUID) row.get("certificate_revision_id"));
    return result;
  }

  public void replaceCertificates(UUID batch, Set<UUID> revisions, UUID actor) {
    jdbc.update("delete from batch_certificates where batch_id=?", batch);
    for (UUID revision : new TreeSet<>(revisions))
      jdbc.update(
          "insert into batch_certificates(batch_id,certificate_revision_id,linked_by) values"
              + " (?,?,?)",
          batch,
          revision,
          actor);
  }
}
