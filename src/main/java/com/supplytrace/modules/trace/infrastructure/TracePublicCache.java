package com.supplytrace.modules.trace.infrastructure;

import java.time.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TracePublicCache {
  private final StringRedisTemplate redis;
  private static final DefaultRedisScript<Long> PUT =
      new DefaultRedisScript<>(
          "local generation=redis.call('GET',KEYS[2]) or '0';if generation==ARGV[1] then"
              + " redis.call('SET',KEYS[1],ARGV[2],'EX',ARGV[3]);return 1;end;return 0;",
          Long.class);
  private static final DefaultRedisScript<Long> INVALIDATE =
      new DefaultRedisScript<>(
          "redis.call('INCR',KEYS[2]);redis.call('EXPIRE',KEYS[2],86400);return"
              + " redis.call('DEL',KEYS[1]);",
          Long.class);

  private String key(String token) {
    return "trace:public:" + token;
  }

  private String generation(String token) {
    return "trace:generation:" + token;
  }

  public boolean contains(String token) {
    try {
      return Boolean.TRUE.equals(redis.hasKey(key(token)));
    } catch (RuntimeException ex) {
      return false;
    }
  }

  public String get(String token) {
    try {
      return redis.opsForValue().get(key(token));
    } catch (RuntimeException ex) {
      return null;
    }
  }

  public String stamp(String token) {
    try {
      return Objects.requireNonNullElse(redis.opsForValue().get(generation(token)), "0");
    } catch (RuntimeException ex) {
      return null;
    }
  }

  public void put(String token, String stamp, String value) {
    if (stamp == null) return;
    try {
      redis.execute(
          PUT,
          List.of(key(token), generation(token)),
          stamp,
          value,
          Integer.toString(600 + ThreadLocalRandom.current().nextInt(61)));
    } catch (RuntimeException ex) {
      /* DB response stays usable during cache outage. */
    }
  }

  /** Reliable consumer path: failure propagates and must roll back its processed-event marker. */
  public void invalidate(String token) {
    redis.execute(INVALIDATE, List.of(key(token), generation(token)));
  }

  public void invalidateBestEffort(String token) {
    try {
      invalidate(token);
    } catch (RuntimeException ex) {
      /* Durable domain event will retry invalidation. */
    }
  }
}
