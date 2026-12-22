package com.supplytrace.shared.events;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;

@Repository
@RequiredArgsConstructor
public class ProcessedEventStore {
  private final JdbcTemplate jdbc;

  @Transactional(propagation = Propagation.MANDATORY)
  public boolean claim(String consumer, UUID event) {
    return jdbc.update(
            "insert into processed_events(consumer_name,event_id) values (?,?) on conflict do"
                + " nothing",
            consumer,
            event)
        > 0;
  }
}
