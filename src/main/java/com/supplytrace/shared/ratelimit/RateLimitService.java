package com.supplytrace.shared.ratelimit;

import com.supplytrace.config.RateLimitProperties;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class RateLimitService {
  private final StringRedisTemplate redis;
  private final RateLimitProperties properties;
  private final AtomicLong retryRedisAt = new AtomicLong();
  private final LinkedHashMap<String, Counter> local = new LinkedHashMap<>();
  private static final RateLimitProperties.Rule EMAIL_COOLDOWN =
      new RateLimitProperties.Rule(1, Duration.ofMinutes(5));

  private record Counter(long count, long expiresAt) {}

  public record Decision(boolean allowed, long retryAfterSeconds) {}

  private static final DefaultRedisScript<List> SCRIPT =
      new DefaultRedisScript<>(
          """
          if ARGV[2]=='1' then
            redis.call('SET',KEYS[1],1,'PX',ARGV[1])
            return {1,tonumber(ARGV[1])}
          end
          local count=redis.call('INCR',KEYS[1])
          if count==1 then redis.call('PEXPIRE',KEYS[1],ARGV[1]) end
          local ttl=redis.call('PTTL',KEYS[1])
          if ttl<0 then redis.call('PEXPIRE',KEYS[1],ARGV[1]);ttl=tonumber(ARGV[1]) end
          return {count,ttl}
          """,
          List.class);

  public Decision check(String group, String identity, RateLimitProperties.Rule rule) {
    if (!properties.enabled()) return new Decision(true, 0);
    return evaluate(group, identity, rule, false);
  }

  // Email cooldown is independent of the optional per-IP/user request limiter.
  public Decision checkEmailCooldown(String purpose, String normalizedEmail) {
    return evaluate("email-cooldown:" + purpose, normalize(normalizedEmail), EMAIL_COOLDOWN, false);
  }

  public void markEmailCooldown(String purpose, String normalizedEmail) {
    evaluate("email-cooldown:" + purpose, normalize(normalizedEmail), EMAIL_COOLDOWN, true);
  }

  private String normalize(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }

  private Decision evaluate(
      String group, String identity, RateLimitProperties.Rule rule, boolean reset) {
    String key = "rate-limit:" + group + ":" + hash(identity);
    long now = System.nanoTime();
    if (now >= retryRedisAt.get()) {
      try {
        var result =
            redis.execute(
                SCRIPT, List.of(key), Long.toString(rule.window().toMillis()), reset ? "1" : "0");
        if (result == null || result.size() != 2)
          throw new IllegalStateException("Invalid limiter response.");
        return decision(
            ((Number) result.get(0)).longValue(),
            ((Number) result.get(1)).longValue(),
            rule.limit());
      } catch (RuntimeException ex) {
        if (retryRedisAt.getAndSet(System.nanoTime() + 5_000_000_000L) <= now)
          log.warn("Redis rate limiter unavailable; using bounded local counters.");
      }
    }
    return fallback(key, rule, reset);
  }

  private synchronized Decision fallback(String key, RateLimitProperties.Rule rule, boolean reset) {
    long now = System.nanoTime();
    var old = local.get(key);
    if (reset || old == null || old.expiresAt() <= now) {
      local.entrySet().removeIf(e -> e.getValue().expiresAt() <= now);
      if (!local.containsKey(key) && local.size() >= properties.fallbackCapacity())
        return new Decision(true, 0);
      old = new Counter(0, now + rule.window().toNanos());
    }
    var next = new Counter(Math.min((long) rule.limit() + 1, old.count() + 1), old.expiresAt());
    local.put(key, next);
    return decision(next.count(), Math.max(1, (next.expiresAt() - now) / 1_000_000), rule.limit());
  }

  private Decision decision(long count, long ttl, int limit) {
    return new Decision(count <= limit, Math.max(1, (Math.max(1, ttl) + 999) / 1000));
  }

  private String hash(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException(ex);
    }
  }
}
