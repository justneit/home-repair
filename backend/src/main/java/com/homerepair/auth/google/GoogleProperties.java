package com.homerepair.auth.google;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * "Sign in with Google" ({@code app.google.*}).
 *
 * @param clientId OAuth 2.0 Web client ID from Google Cloud Console ({@code GOOGLE_CLIENT_ID}); the
 *     feature is disabled while blank. ID tokens must be issued for this audience.
 */
@ConfigurationProperties("app.google")
public record GoogleProperties(String clientId) {

  public boolean enabled() {
    return clientId != null && !clientId.isBlank();
  }
}
