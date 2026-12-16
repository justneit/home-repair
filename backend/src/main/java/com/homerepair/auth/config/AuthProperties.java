package com.homerepair.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Session settings ({@code app.auth.*}).
 *
 * @param refreshTokenExpirationSeconds absolute session lifetime, counted from login; rotation does
 *     not extend it
 * @param refreshReuseGraceSeconds window in which presenting an already-rotated token is treated as
 *     a concurrent refresh (rejected with 401) rather than as token theft (whole session revoked)
 * @param bcryptStrength BCrypt work factor (log2 rounds)
 * @param cookie refresh cookie attributes
 */
@ConfigurationProperties("app.auth")
public record AuthProperties(
    long refreshTokenExpirationSeconds,
    long refreshReuseGraceSeconds,
    int bcryptStrength,
    Cookie cookie) {

  /**
   * @param secure send the cookie over HTTPS only; must be {@code true} in production
   * @param sameSite {@code Strict}, {@code Lax} or {@code None}
   */
  public record Cookie(boolean secure, String sameSite) {}
}
