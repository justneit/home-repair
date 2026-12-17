package com.homerepair.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration for the local self-trained Python AI service ({@code app.ai.*}).
 *
 * @param enabled whether AI assistant calls are enabled (defaults to {@code true})
 * @param baseUrl local FastAPI origin (defaults to {@code http://127.0.0.1:8000})
 * @param timeout connect and read timeout per inference request
 * @param requestsPerMinute max requests allowed per customer per minute
 */
@ConfigurationProperties("app.ai")
public record AiProperties(
    Boolean enabled, String baseUrl, Duration timeout, int requestsPerMinute) {

  public AiProperties {
    if (enabled == null) enabled = true;
    if (baseUrl == null || baseUrl.isBlank()) baseUrl = "http://127.0.0.1:8000";
    if (timeout == null) timeout = Duration.ofSeconds(4);
    if (requestsPerMinute <= 0) requestsPerMinute = 30;
  }

  public boolean isEnabled() {
    return Boolean.TRUE.equals(enabled);
  }
}
