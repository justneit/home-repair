package com.homerepair.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.homerepair.auth.bootstrap.AdminBootstrapProperties;
import com.homerepair.auth.bootstrap.AdminBootstrapRunner;
import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.service.UserService;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

class AdminBootstrapIntegrationTest extends AbstractIntegrationTest {

  private static final String ADMIN_EMAIL = "admin@example.com";
  private static final String ADMIN_PASSWORD = "AdminPassword123";

  @Autowired private UserService userService;
  @Autowired private Validator validator;

  @Test
  void doesNothingWhenDisabled() {
    run(new AdminBootstrapProperties(false, ADMIN_EMAIL, ADMIN_PASSWORD, "Admin", "0901234567"));

    assertThat(userCount()).isZero();
  }

  @Test
  void createsAdminOnceWithHashedPasswordAndKeepsExistingCredentials() {
    AdminBootstrapProperties properties = enabled(ADMIN_EMAIL, ADMIN_PASSWORD);

    run(properties);
    String hash = passwordHash(ADMIN_EMAIL);
    run(new AdminBootstrapProperties(true, ADMIN_EMAIL, "AnotherPassword9", "Admin", "0901234567"));

    assertThat(userCount()).isEqualTo(1);
    assertThat(jdbc.queryForObject("SELECT role FROM users", String.class)).isEqualTo("ADMIN");
    assertThat(hash).startsWith("$2").isNotEqualTo(ADMIN_PASSWORD);
    assertThat(passwordHash(ADMIN_EMAIL)).isEqualTo(hash);
  }

  @Test
  void bootstrappedAdminCanLogInAndOnlyReachAdminArea() {
    run(enabled(ADMIN_EMAIL, ADMIN_PASSWORD));

    String token = accessToken(login(ADMIN_EMAIL, ADMIN_PASSWORD));

    assertThat(
            mvc.get()
                .uri("/api/v1/admin/ping")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .exchange())
        .hasStatus(HttpStatus.NOT_FOUND);
    assertThat(
            mvc.get()
                .uri("/api/v1/customer/ping")
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .exchange())
        .hasStatus(HttpStatus.FORBIDDEN);
  }

  @Test
  void neverPromotesExistingNonAdminAccount() {
    register(ADMIN_EMAIL, "0912345678", "CUSTOMER");

    run(enabled(ADMIN_EMAIL, ADMIN_PASSWORD));

    assertThat(jdbc.queryForObject("SELECT role FROM users", String.class)).isEqualTo("CUSTOMER");
    assertThat(login(ADMIN_EMAIL, ADMIN_PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void failsOnIncompleteConfigurationWithoutLeakingPassword() {
    String weakPassword = "weak";

    assertThatThrownBy(() -> run(new AdminBootstrapProperties(true, "", weakPassword, "", "")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("ADMIN_EMAIL")
        .hasMessageContaining("ADMIN_PASSWORD")
        .hasMessageContaining("ADMIN_FULL_NAME")
        .hasMessageContaining("ADMIN_PHONE_NUMBER")
        .message()
        .doesNotContain("=" + weakPassword);
    assertThat(userCount()).isZero();
  }

  private void run(AdminBootstrapProperties properties) {
    new AdminBootstrapRunner(properties, userService, validator)
        .run(new DefaultApplicationArguments());
  }

  private static AdminBootstrapProperties enabled(String email, String password) {
    return new AdminBootstrapProperties(true, email, password, "System Admin", "0901234567");
  }

  private int userCount() {
    return jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
  }

  private String passwordHash(String email) {
    return jdbc.queryForObject(
        "SELECT password_hash FROM users WHERE email = ?", String.class, email);
  }
}
