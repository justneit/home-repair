package com.homerepair.worker.ekyc;

import java.time.Duration;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Automated identity checks of worker applications ({@code app.ekyc.*}). Keys stay on the server.
 *
 * @param mode {@code auto} (VNPT when its credentials are set, otherwise {@code mock} or off, see
 *     {@code mockWhenUnconfigured}), {@code vnpt}, {@code mock} or {@code off}
 * @param mockWhenUnconfigured development only: {@code auto} uses simulated results without
 *     credentials
 * @param mockOutcome result simulated by the mock provider: PASS, REVIEW or FAIL
 * @param idHashSecret HMAC key for identity numbers; changing it breaks duplicate detection
 * @param timeout connect and read timeout of one provider request
 * @param maxAttempts tries per application before the check is left to the administrator
 * @param maxChecksPerDay ceiling of checks in 24 hours; further checks wait in the queue
 */
@ConfigurationProperties("app.ekyc")
public record EkycProperties(
    String mode,
    boolean mockWhenUnconfigured,
    EkycOutcome mockOutcome,
    Vnpt vnpt,
    String idHashSecret,
    Duration timeout,
    int maxAttempts,
    int maxChecksPerDay) {

  public enum Provider {
    OFF,
    MOCK,
    VNPT
  }

  /**
   * Credentials from "Quản lý token" of the VNPT eKYC dashboard.
   *
   * @param accessToken with or without the "Bearer" prefix the dashboard may show
   */
  public record Vnpt(String baseUrl, String tokenId, String tokenKey, String accessToken) {
    public Vnpt {
      baseUrl = isBlank(baseUrl) ? "https://api.idg.vnpt.vn" : baseUrl.trim();
      tokenId = tokenId == null ? "" : tokenId.trim();
      tokenKey = tokenKey == null ? "" : tokenKey.trim();
      accessToken =
          accessToken == null ? "" : accessToken.trim().replaceFirst("(?i)^bearer\\s+", "");
    }

    boolean anySet() {
      return !(tokenId.isEmpty() && tokenKey.isEmpty() && accessToken.isEmpty());
    }

    boolean complete() {
      return !(tokenId.isEmpty() || tokenKey.isEmpty() || accessToken.isEmpty());
    }

    /** Never prints the keys. */
    @Override
    public String toString() {
      return "Vnpt[baseUrl=" + baseUrl + "]";
    }
  }

  public EkycProperties {
    mode = isBlank(mode) ? "auto" : mode.trim().toLowerCase(Locale.ROOT);
    if (mockOutcome == null) mockOutcome = EkycOutcome.PASS;
    if (vnpt == null) vnpt = new Vnpt(null, null, null, null);
    if (timeout == null) timeout = Duration.ofSeconds(30);
    if (maxAttempts <= 0) maxAttempts = 3;
    if (maxChecksPerDay <= 0) maxChecksPerDay = 200;
    if (resolve(mode, mockWhenUnconfigured, vnpt) == Provider.VNPT) {
      if (!vnpt.complete()) {
        throw new IllegalStateException(
            "VNPT eKYC needs VNPT_EKYC_TOKEN_ID, VNPT_EKYC_TOKEN_KEY and VNPT_EKYC_ACCESS_TOKEN");
      }
      if (isBlank(idHashSecret) || idHashSecret.length() < 32) {
        throw new IllegalStateException(
            "app.ekyc.id-hash-secret (EKYC_ID_HASH_SECRET) must have at least 32 characters");
      }
    }
  }

  public Provider provider() {
    return resolve(mode, mockWhenUnconfigured, vnpt);
  }

  public boolean enabled() {
    return provider() != Provider.OFF;
  }

  private static Provider resolve(String mode, boolean mockWhenUnconfigured, Vnpt vnpt) {
    return switch (mode) {
      case "vnpt" -> Provider.VNPT;
      case "mock" -> Provider.MOCK;
      case "off" -> Provider.OFF;
      case "auto" ->
          vnpt.anySet() ? Provider.VNPT : mockWhenUnconfigured ? Provider.MOCK : Provider.OFF;
      default -> throw new IllegalStateException("Unknown app.ekyc.mode: " + mode);
    };
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  /** Never prints the keys. */
  @Override
  public String toString() {
    return "EkycProperties[provider=" + provider() + ", vnpt=" + vnpt + "]";
  }
}
