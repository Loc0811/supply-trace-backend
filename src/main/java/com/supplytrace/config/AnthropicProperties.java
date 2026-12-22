package com.supplytrace.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.ai.anthropic")
public record AnthropicProperties(
    @DefaultValue("") String apiKey,
    @DefaultValue("claude-haiku-4-5-20251001") String model,
    @DefaultValue("https://api.anthropic.com") URI baseUrl,
    @DefaultValue("PT30S") Duration timeout) {
  @Override
  public String toString() {
    return "AnthropicProperties[credentials=redacted]";
  }
}
