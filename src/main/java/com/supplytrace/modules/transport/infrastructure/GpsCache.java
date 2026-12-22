package com.supplytrace.modules.transport.infrastructure;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class GpsCache {
  public record AreaState(
      String confirmedAreaCode,
      String candidateAreaCode,
      int candidateCount,
      long lastOccurredAtMillis) {}

  private record Cached(AreaState state, String latest, long touched) {}

  private final StringRedisTemplate redis;
  private final ObjectMapper json;
  private final ConcurrentHashMap<UUID, Cached> fallback = new ConcurrentHashMap<>();
  private static final DefaultRedisScript<Long> LATEST =
      new DefaultRedisScript<>(
          "local old=redis.call('GET',KEYS[1]); if not old or"
              + " tonumber(cjson.decode(old).occurredAtEpochMillis)<=tonumber(ARGV[1]) then"
              + " redis.call('SET',KEYS[1],ARGV[2],'EX',86400);return 1;end;return 0;",
          Long.class);
  private static final DefaultRedisScript<Long> STATE =
      new DefaultRedisScript<>(
          "local old=redis.call('GET',KEYS[1]); if not old or"
              + " tonumber(cjson.decode(old).lastOccurredAtMillis)<=tonumber(ARGV[1]) then"
              + " redis.call('SET',KEYS[1],ARGV[2],'EX',86400);return 1;end;return 0;",
          Long.class);

  public AreaState state(UUID trip) {
    Cached local = fallback.get(trip);
    AreaState selected =
        local == null ? new AreaState(null, null, 0, Long.MIN_VALUE) : local.state();
    try {
      String raw = redis.opsForValue().get("trip:area-state:" + trip);
      if (raw != null) {
        var remote = json.readValue(raw, AreaState.class);
        if (remote.lastOccurredAtMillis() > selected.lastOccurredAtMillis()) selected = remote;
      }
    } catch (RuntimeException ex) {
      /* PG confirmed events remain authoritative during Redis outage. */
    }
    return selected;
  }

  public void committed(UUID trip, AreaState state, String latest) {
    long now = System.currentTimeMillis();
    if (fallback.size() > 2000)
      fallback.entrySet().removeIf(e -> e.getValue().touched() < now - 3600000);
    if (fallback.size() > 3000) fallback.clear();
    fallback.compute(
        trip,
        (k, old) -> {
          if (old != null && old.state().lastOccurredAtMillis() > state.lastOccurredAtMillis())
            return old;
          return new Cached(state, latest == null && old != null ? old.latest() : latest, now);
        });
    try {
      redis.execute(
          STATE,
          List.of("trip:area-state:" + trip),
          Long.toString(state.lastOccurredAtMillis()),
          json.writeValueAsString(state));
      if (latest != null)
        redis.execute(
            LATEST,
            List.of("trip:latest:" + trip),
            Long.toString(state.lastOccurredAtMillis()),
            latest);
    } catch (RuntimeException ex) {
      /* Durable journey has committed; retry/cache recovery must not roll it back. */
    }
  }

  public JsonNode latest(UUID trip) {
    String value = null;
    try {
      value = redis.opsForValue().get("trip:latest:" + trip);
    } catch (RuntimeException ex) {
      /* local fallback below */
    }
    if (value == null) {
      var local = fallback.get(trip);
      if (local != null && local.touched() > System.currentTimeMillis() - 86400000)
        value = local.latest();
    }
    return value == null ? null : json.readTree(value);
  }
}
