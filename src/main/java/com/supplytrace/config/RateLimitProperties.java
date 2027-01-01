package com.supplytrace.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.rate-limit")
public record RateLimitProperties(
    boolean enabled, Rule auth, Rule publicTrace, Rule gps, Rule search, int fallbackCapacity) {
  public record Rule(int limit, Duration window) {
    public Rule {
      if (limit < 1
          || window == null
          || window.isNegative()
          || window.isZero()
          || window.toMillis() < 1)
        throw new IllegalArgumentException("Rate limit and window must be positive.");
    }
  }

  public RateLimitProperties {
    if (auth == null
        || publicTrace == null
        || gps == null
        || search == null
        || fallbackCapacity < 1)
      throw new IllegalArgumentException(
          "All rate limit groups and a bounded fallback capacity are required.");
  }
}
