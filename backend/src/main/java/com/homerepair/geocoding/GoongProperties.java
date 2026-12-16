package com.homerepair.geocoding;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Goong.io address lookup ({@code app.goong.*}). The API key stays on the server; browsers call
 * {@link GeocodingController} instead of Goong.
 *
 * @param apiKey Goong REST API key ({@code GOONG_API_KEY}); address lookup is disabled when blank
 * @param baseUrl Goong REST API origin
 * @param timeout connect and read timeout for one Goong request
 * @param requestsPerMinute lookups allowed per customer per minute (protects the paid quota)
 */
@ConfigurationProperties("app.goong")
public record GoongProperties(
    String apiKey, String baseUrl, Duration timeout, int requestsPerMinute) {

  public GoongProperties {
    if (baseUrl == null || baseUrl.isBlank()) baseUrl = "https://rsapi.goong.io";
    if (timeout == null) timeout = Duration.ofSeconds(8);
    if (requestsPerMinute <= 0) requestsPerMinute = 30;
  }

  public boolean configured() {
    return apiKey != null && !apiKey.isBlank();
  }

  @Override
  public String toString() {
    return "GoongProperties[baseUrl=" + baseUrl + ", configured=" + configured() + "]";
  }
}
