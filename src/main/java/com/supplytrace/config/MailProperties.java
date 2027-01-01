package com.supplytrace.config;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.mail")
public record MailProperties(boolean enabled, String from, String frontendBaseUrl) {
  public MailProperties {
    from = from == null ? "" : from.trim();
    frontendBaseUrl =
        frontendBaseUrl == null || frontendBaseUrl.isBlank()
            ? "http://localhost:5173"
            : frontendBaseUrl.trim().replaceAll("/+$", "");
    URI url = URI.create(frontendBaseUrl);
    if (!("http".equalsIgnoreCase(url.getScheme()) || "https".equalsIgnoreCase(url.getScheme()))
        || url.getHost() == null
        || url.getRawUserInfo() != null
        || url.getRawQuery() != null
        || url.getRawFragment() != null)
      throw new IllegalArgumentException("APP_FRONTEND_BASE_URL must be an HTTP(S) base URL.");
  }
}
