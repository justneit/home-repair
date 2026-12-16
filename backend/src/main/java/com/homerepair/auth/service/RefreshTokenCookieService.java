package com.homerepair.auth.service;

import com.homerepair.auth.config.AuthProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.web.util.WebUtils;

/** Builds the HttpOnly refresh cookie. Set and clear use identical attributes. */
@Service
public class RefreshTokenCookieService {

  public static final String COOKIE_NAME = "hr_refresh_token";
  public static final String COOKIE_PATH = "/api/v1/auth";
  private static final Set<String> SAME_SITE_VALUES = Set.of("Strict", "Lax", "None");

  private final AuthProperties.Cookie cookie;
  private final Clock clock;

  public RefreshTokenCookieService(AuthProperties properties, Clock clock) {
    this.cookie = properties.cookie();
    if (!SAME_SITE_VALUES.contains(cookie.sameSite())) {
      throw new IllegalStateException("AUTH_COOKIE_SAME_SITE must be Strict, Lax or None");
    }
    if ("None".equals(cookie.sameSite()) && !cookie.secure()) {
      throw new IllegalStateException("SameSite=None requires AUTH_COOKIE_SECURE=true");
    }
    this.clock = clock;
  }

  public String readToken(HttpServletRequest request) {
    Cookie found = WebUtils.getCookie(request, COOKIE_NAME);
    return found == null || found.getValue().isBlank() ? null : found.getValue();
  }

  public ResponseCookie create(String rawToken, Instant expiresAt) {
    Duration maxAge = Duration.between(clock.instant(), expiresAt);
    return builder(rawToken).maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge).build();
  }

  public ResponseCookie clear() {
    return builder("").maxAge(Duration.ZERO).build();
  }

  private ResponseCookie.ResponseCookieBuilder builder(String value) {
    return ResponseCookie.from(COOKIE_NAME, value)
        .httpOnly(true)
        .secure(cookie.secure())
        .sameSite(cookie.sameSite())
        .path(COOKIE_PATH);
  }
}
