package com.supplytrace.modules.production.infrastructure;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JournalFilesRepository {
  private final JdbcTemplate jdbc;

  public void attach(UUID revision, Collection<UUID> files) {
    for (UUID file : files)
      jdbc.update(
          "insert into journal_revision_files(journal_revision_id,file_id) values (?,?)",
          revision,
          file);
  }

  public List<UUID> files(UUID revision) {
    return jdbc.query(
        "select file_id from journal_revision_files where journal_revision_id=? order by file_id",
        (r, n) -> r.getObject(1, UUID.class),
        revision);
  }
}
