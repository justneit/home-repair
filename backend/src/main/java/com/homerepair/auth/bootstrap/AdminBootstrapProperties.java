package com.homerepair.auth.bootstrap;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Initial admin account ({@code app.admin-bootstrap.*}), supplied through {@code
 * ADMIN_BOOTSTRAP_ENABLED}, {@code ADMIN_EMAIL}, {@code ADMIN_PASSWORD}, {@code ADMIN_FULL_NAME}
 * and {@code ADMIN_PHONE_NUMBER}. Disabled by default; there are no default credentials.
 */
@ConfigurationProperties("app.admin-bootstrap")
public record AdminBootstrapProperties(
    boolean enabled, String email, String password, String fullName, String phoneNumber) {

  @Override
  public String toString() {
    return "AdminBootstrapProperties[enabled=" + enabled + ", email=" + email + "]";
  }
}
