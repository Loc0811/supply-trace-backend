package com.supplytrace.modules.certification.infrastructure;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ExtractionEventRepository {
  private final JdbcTemplate jdbc;
  private static final String CONSUMER = "ai-extraction-worker";

  public boolean processed(UUID event) {
    return Boolean.TRUE.equals(
        jdbc.queryForObject(
            "select exists(select 1 from processed_events where consumer_name=? and event_id=?)",
            Boolean.class,
            CONSUMER,
            event));
  }

  public void mark(UUID event) {
    jdbc.update(
        "insert into processed_events(consumer_name,event_id) values (?,?) on conflict do nothing",
        CONSUMER,
        event);
  }
}
