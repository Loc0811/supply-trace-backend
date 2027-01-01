package com.supplytrace.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.auth")
public record AuthProperties(
    String jwtSecret,
    Duration accessTtl,
    Duration refreshTtl,
    String bootstrapAdminEmail,
    String bootstrapAdminPassword,
    boolean devLogAccountTokens,
    boolean requireEmailVerification) {
  public AuthProperties {
    if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32)
      throw new IllegalArgumentException("APP_JWT_SECRET must contain at least 32 UTF-8 bytes.");
    if (accessTtl == null
        || accessTtl.isNegative()
        || accessTtl.isZero()
        || refreshTtl == null
        || refreshTtl.compareTo(accessTtl) <= 0)
      throw new IllegalArgumentException(
          "JWT TTLs must be positive and refresh TTL must exceed access TTL.");
  }
}
