package com.homerepair.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.security.jwt.JwtProperties;
import com.homerepair.security.jwt.JwtService;
import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class AuthControllerIntegrationTest extends AbstractIntegrationTest {

  private static final String CUSTOMER_EMAIL = "customer@example.com";
  private static final String CUSTOMER_PHONE = "0901234567";

  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JwtProperties jwtProperties;
  @Autowired private UserService users;

  @Nested
  class Register {

    @Test
    void registersCustomerWithNormalizedContactData() throws Exception {
      MvcTestResult result = register("  Customer@Example.COM ", "+84 90 123 4567", "CUSTOMER");

      assertThat(result).hasStatus(HttpStatus.CREATED);
      assertThat(result).bodyJson().extractingPath("$.email").isEqualTo(CUSTOMER_EMAIL);
      assertThat(result).bodyJson().extractingPath("$.phoneNumber").isEqualTo(CUSTOMER_PHONE);
      assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("CUSTOMER");
      assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("ACTIVE");
      assertThat(result).bodyJson().hasPath("$.id");
      assertThat(result.getResponse().getContentAsString()).doesNotContainIgnoringCase("password");
    }

    @Test
    void refusesWorkersSoVerificationCannotBeBypassed() {
      MvcTestResult result = register("worker@example.com", "0912345678", "WORKER");

      assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_ERROR");
      assertThat(result).bodyJson().hasPath("$.fieldErrors.role");
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isZero();
    }

    @Test
    void customerResponseHasNoVerificationStatus() {
      MvcTestResult result = register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");

      assertThat(result).bodyJson().doesNotHavePath("$.workerVerificationStatus");
    }

    @Test
    void storesOnlyBcryptHashOfPassword() {
      register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");

      String hash =
          jdbc.queryForObject(
              "SELECT password_hash FROM users WHERE email = ?", String.class, CUSTOMER_EMAIL);
      assertThat(hash).isNotEqualTo(PASSWORD).startsWith("$2");
      assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
    }

    @Test
    void rejectsAdminAndUnknownRoles() {
      for (String role : List.of("ADMIN", "SUPERUSER", "")) {
        MvcTestResult result = register("x" + role + "@example.com", "0987654321", role);

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_ERROR");
        assertThat(result).bodyJson().hasPath("$.fieldErrors.role");
      }
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isZero();
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() {
      register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");

      MvcTestResult result = register("CUSTOMER@example.com", "0987654321", "CUSTOMER");

      assertThat(result).hasStatus(HttpStatus.CONFLICT);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("EMAIL_ALREADY_EXISTS");
    }

    @Test
    void rejectsDuplicatePhoneInAnotherFormat() {
      register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");

      MvcTestResult result = register("other@example.com", "84901234567", "CUSTOMER");

      assertThat(result).hasStatus(HttpStatus.CONFLICT);
      assertThat(result)
          .bodyJson()
          .extractingPath("$.code")
          .isEqualTo("PHONE_NUMBER_ALREADY_EXISTS");
    }

    @Test
    void rejectsInvalidData() {
      MvcTestResult result =
          post("/api/v1/auth/register")
              .contentType(MediaType.APPLICATION_JSON)
              .content(
                  """
                  {"fullName":" ","email":"not-an-email","phoneNumber":"12345",
                   "password":"short","role":"CUSTOMER"}
                  """)
              .exchange();

      assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("VALIDATION_ERROR");
      assertThat(result)
          .bodyJson()
          .extractingPath("$.fieldErrors")
          .asMap()
          .containsOnlyKeys(
              "fullName", "email", "phoneNumber", "password", "emailVerificationToken");
    }

    @Test
    void rejectsPasswordsBeyondBcryptLimit() {
      MvcTestResult result =
          post("/api/v1/auth/register")
              .contentType(MediaType.APPLICATION_JSON)
              .content(
                  """
                  {"fullName":"A","email":"a@example.com","phoneNumber":"0901234567",
                   "password":"%s","role":"CUSTOMER"}
                  """
                      .formatted("a".repeat(73)))
              .exchange();

      assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
      assertThat(result).bodyJson().hasPath("$.fieldErrors.password");
    }

    @Test
    void rejectsMalformedJson() {
      MvcTestResult result =
          post("/api/v1/auth/register")
              .contentType(MediaType.APPLICATION_JSON)
              .content("{not json")
              .exchange();

      assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("MALFORMED_REQUEST");
    }
  }

  @Nested
  class Login {

    @Test
    void returnsAccessTokenAndSetsHardenedRefreshCookie() {
      register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");

      MvcTestResult result = login("Customer@Example.com", PASSWORD);

      assertThat(result).hasStatusOk();
      assertThat(result).bodyJson().extractingPath("$.tokenType").isEqualTo("Bearer");
      assertThat(result).bodyJson().extractingPath("$.expiresIn").isEqualTo(900);
      assertThat(result).bodyJson().extractingPath("$.user.email").isEqualTo(CUSTOMER_EMAIL);
      assertThat(result).bodyJson().doesNotHavePath("$.refreshToken");
      String cookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
      assertThat(cookie)
          .startsWith("hr_refresh_token=")
          .contains("Path=/api/v1/auth", "HttpOnly", "Secure", "SameSite=Strict", "Max-Age=")
          .doesNotContain("Domain=");

      String rawRefreshToken = refreshCookieValue(result);
      List<String> storedHashes =
          jdbc.queryForList("SELECT token_hash FROM refresh_tokens", String.class);
      assertThat(storedHashes).hasSize(1).doesNotContain(rawRefreshToken);
      assertThat(storedHashes.getFirst()).hasSize(64);
    }

    @Test
    void returnsGenericErrorForWrongPasswordOrUnknownEmail() {
      register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");

      for (MvcTestResult result :
          List.of(login(CUSTOMER_EMAIL, "WrongPassword1"), login("nobody@example.com", PASSWORD))) {
        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("INVALID_CREDENTIALS");
        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
      }
    }

    @Test
    void rejectsInactiveAndSuspendedAccounts() {
      register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");

      for (Map.Entry<String, String> entry :
          Map.of("INACTIVE", "ACCOUNT_INACTIVE", "SUSPENDED", "ACCOUNT_SUSPENDED").entrySet()) {
        setStatus(CUSTOMER_EMAIL, entry.getKey());
        MvcTestResult result = login(CUSTOMER_EMAIL, PASSWORD);

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(entry.getValue());
      }
      assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM refresh_tokens", Integer.class))
          .isZero();
    }

    @Test
    void doesNotRevealAccountStatusForWrongPassword() {
      register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");
      setStatus(CUSTOMER_EMAIL, "SUSPENDED");

      MvcTestResult result = login(CUSTOMER_EMAIL, "WrongPassword1");

      assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("INVALID_CREDENTIALS");
    }

    @Test
    void rejectsRequestsFromUntrustedOrMissingOrigin() {
      register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");
      String body = "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(CUSTOMER_EMAIL, PASSWORD);

      MvcTestResult noOrigin =
          mvc.post()
              .uri("/api/v1/auth/login")
              .contentType(MediaType.APPLICATION_JSON)
              .content(body)
              .exchange();
      MvcTestResult badReferer =
          mvc.post()
              .uri("/api/v1/auth/login")
              .header(HttpHeaders.REFERER, "https://evil.example/page")
              .contentType(MediaType.APPLICATION_JSON)
              .content(body)
              .exchange();

      for (MvcTestResult result : List.of(noOrigin, badReferer)) {
        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("INVALID_ORIGIN");
      }
    }
  }

  @Nested
  class Refresh {

    @Test
    void rotatesTokenWithinSameSessionAndKeepsSessionExpiry() {
      String first = loginCustomerAndGetRefreshToken();
      Map<String, Object> before = tokenRow();

      MvcTestResult result = refresh(first);

      assertThat(result).hasStatusOk();
      assertThat(result).bodyJson().extractingPath("$.user.email").isEqualTo(CUSTOMER_EMAIL);
      assertThat(accessToken(result)).isNotBlank();
      String second = refreshCookieValue(result);
      assertThat(second).isNotEqualTo(first);

      List<Map<String, Object>> rows =
          jdbc.queryForList(
              "SELECT token_family_id, expires_at, revoked_at FROM refresh_tokens ORDER BY id");
      assertThat(rows).hasSize(2);
      assertThat(rows.get(0).get("revoked_at")).isNotNull();
      assertThat(rows.get(1).get("revoked_at")).isNull();
      assertThat(rows.get(1).get("token_family_id")).isEqualTo(before.get("token_family_id"));
      assertThat(rows.get(1).get("expires_at")).isEqualTo(before.get("expires_at"));

      assertThat(refresh(second)).hasStatusOk();
    }

    @Test
    void worksWithoutAnyAccessToken() {
      String token = loginCustomerAndGetRefreshToken();

      MvcTestResult result =
          post("/api/v1/auth/refresh")
              .header(HttpHeaders.AUTHORIZATION, bearer("expired.or.garbage"))
              .cookie(
                  new jakarta.servlet.http.Cookie(
                      com.homerepair.auth.service.RefreshTokenCookieService.COOKIE_NAME, token))
              .exchange();

      assertThat(result).hasStatusOk();
    }

    @Test
    void detectsReuseOfRotatedTokenAndRevokesWholeSession() {
      String first = loginCustomerAndGetRefreshToken();
      String second = refreshCookieValue(refresh(first));
      // Move the first token's revocation outside the concurrency grace period.
      jdbc.update(
          "UPDATE refresh_tokens SET revoked_at = DATE_SUB(revoked_at, INTERVAL 1 MINUTE)"
              + " WHERE revoked_at IS NOT NULL");

      MvcTestResult reuse = refresh(first);

      assertThat(reuse).hasStatus(HttpStatus.UNAUTHORIZED);
      assertThat(reuse).bodyJson().extractingPath("$.code").isEqualTo("REFRESH_TOKEN_REVOKED");
      assertThat(reuse.getResponse().getHeader(HttpHeaders.SET_COOKIE)).contains("Max-Age=0");
      assertThat(activeTokenCount()).isZero();
      assertThat(refresh(second)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void rejectsRecentlyRotatedTokenWithoutKillingSession() {
      String first = loginCustomerAndGetRefreshToken();
      String second = refreshCookieValue(refresh(first));

      assertThat(refresh(first)).hasStatus(HttpStatus.UNAUTHORIZED);
      assertThat(refresh(second)).hasStatusOk();
    }

    @Test
    void rejectsExpiredToken() {
      String token = loginCustomerAndGetRefreshToken();
      jdbc.update(
          "UPDATE refresh_tokens SET expires_at = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 SECOND)");

      MvcTestResult result = refresh(token);

      assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("REFRESH_TOKEN_EXPIRED");
    }

    @Test
    void rejectsMissingAndUnknownTokens() {
      for (MvcTestResult result : List.of(refresh(null), refresh("unknown-token"))) {
        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("REFRESH_TOKEN_INVALID");
      }
    }

    @Test
    void endsSessionWhenAccountIsNoLongerActive() {
      String token = loginCustomerAndGetRefreshToken();
      setStatus(CUSTOMER_EMAIL, "SUSPENDED");

      assertThat(refresh(token)).hasStatus(HttpStatus.UNAUTHORIZED);
      assertThat(activeTokenCount()).isZero();
    }
  }

  @Nested
  class Logout {

    @Test
    void revokesSessionClearsCookieAndIsIdempotent() {
      String token = loginCustomerAndGetRefreshToken();
      jakarta.servlet.http.Cookie cookie =
          new jakarta.servlet.http.Cookie(
              com.homerepair.auth.service.RefreshTokenCookieService.COOKIE_NAME, token);

      MvcTestResult result = post("/api/v1/auth/logout").cookie(cookie).exchange();

      assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
      assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE))
          .startsWith("hr_refresh_token=;")
          .contains("Max-Age=0", "Path=/api/v1/auth", "HttpOnly", "SameSite=Strict");
      assertThat(activeTokenCount()).isZero();
      assertThat(refresh(token)).hasStatus(HttpStatus.UNAUTHORIZED);

      assertThat(post("/api/v1/auth/logout").cookie(cookie).exchange())
          .hasStatus(HttpStatus.NO_CONTENT);
      assertThat(post("/api/v1/auth/logout").exchange()).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void worksWithExpiredAccessToken() {
      MvcTestResult result =
          post("/api/v1/auth/logout")
              .header(HttpHeaders.AUTHORIZATION, bearer(expiredAccessToken(1L, Role.CUSTOMER)))
              .exchange();

      assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
    }
  }

  @Nested
  class CurrentUser {

    @Test
    void returnsSafeAccountInformation() {
      register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");
      String token = accessToken(login(CUSTOMER_EMAIL, PASSWORD));

      MvcTestResult result =
          mvc.get()
              .uri("/api/v1/auth/me")
              .header(HttpHeaders.AUTHORIZATION, bearer(token))
              .exchange();

      assertThat(result).hasStatusOk();
      assertThat(result).bodyJson().extractingPath("$.email").isEqualTo(CUSTOMER_EMAIL);
      assertThat(result)
          .bodyJson()
          .extractingPath("$")
          .asMap()
          .containsOnlyKeys(
              "id",
              "fullName",
              "email",
              "phoneNumber",
              "role",
              "status",
              "createdAt",
              "googleOnly");
    }

    @Test
    void requiresValidAccessToken() {
      assertUnauthorized(mvc.get().uri("/api/v1/auth/me").exchange(), "UNAUTHORIZED");
      assertUnauthorized(
          mvc.get()
              .uri("/api/v1/auth/me")
              .header(HttpHeaders.AUTHORIZATION, bearer("malformed"))
              .exchange(),
          "INVALID_TOKEN");
      assertUnauthorized(
          mvc.get()
              .uri("/api/v1/auth/me")
              .header(HttpHeaders.AUTHORIZATION, bearer(expiredAccessToken(1L, Role.CUSTOMER)))
              .exchange(),
          "TOKEN_EXPIRED");
    }
  }

  @Nested
  class RoleAuthorization {

    @Test
    void eachRoleReachesOnlyItsOwnArea() {
      // The worker area path is the verification area, which needs no approved verification.
      Map<Role, String> areas =
          Map.of(
              Role.CUSTOMER, "customer", Role.WORKER, "worker/verification", Role.ADMIN, "admin");
      JwtService jwtService = new JwtService(jwtProperties, Clock.systemUTC());

      Number customerId = json(register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER"), "$.id");
      long workerId =
          users
              .createUser("Worker", "worker-role@example.com", "0912345678", PASSWORD, Role.WORKER)
              .getId();
      long adminId =
          users
              .createUser("Admin", "admin-role@example.com", "0923456789", PASSWORD, Role.ADMIN)
              .getId();
      Map<Role, Long> ids =
          Map.of(Role.CUSTOMER, customerId.longValue(), Role.WORKER, workerId, Role.ADMIN, adminId);
      for (Role role : Role.values()) {
        String token = jwtService.issueAccessToken(ids.get(role), role).token();
        for (Map.Entry<Role, String> area : areas.entrySet()) {
          MvcTestResult result =
              mvc.get()
                  .uri("/api/v1/" + area.getValue() + "/ping")
                  .header(HttpHeaders.AUTHORIZATION, bearer(token))
                  .exchange();
          // No endpoints exist yet: 404 means authorization passed, 403 means it was denied.
          HttpStatus expected = area.getKey() == role ? HttpStatus.NOT_FOUND : HttpStatus.FORBIDDEN;
          assertThat(result).as(role + " -> " + area.getValue()).hasStatus(expected);
        }
      }
    }

    @Test
    void returns401WithoutAuthenticationAnd403JsonWithoutRole() {
      assertUnauthorized(mvc.get().uri("/api/v1/admin/ping").exchange(), "UNAUTHORIZED");

      register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");
      String customerToken = accessToken(login(CUSTOMER_EMAIL, PASSWORD));
      MvcTestResult result =
          mvc.get()
              .uri("/api/v1/admin/ping")
              .header(HttpHeaders.AUTHORIZATION, bearer(customerToken))
              .exchange();
      assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("FORBIDDEN");
    }

    @Test
    void deniesUnlistedEndpoints() {
      assertThat(mvc.get().uri("/api/anything").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
    }
  }

  private String loginCustomerAndGetRefreshToken() {
    register(CUSTOMER_EMAIL, CUSTOMER_PHONE, "CUSTOMER");
    return refreshCookieValue(login(CUSTOMER_EMAIL, PASSWORD));
  }

  private Map<String, Object> tokenRow() {
    return jdbc.queryForMap("SELECT token_family_id, expires_at FROM refresh_tokens");
  }

  private int activeTokenCount() {
    return jdbc.queryForObject(
        "SELECT COUNT(*) FROM refresh_tokens WHERE revoked_at IS NULL", Integer.class);
  }

  private void setStatus(String email, String status) {
    jdbc.update("UPDATE users SET status = ? WHERE email = ?", status, email);
  }

  private String expiredAccessToken(Long userId, Role role) {
    Clock past = Clock.fixed(Instant.now().minusSeconds(3600), ZoneOffset.UTC);
    return new JwtService(jwtProperties, past).issueAccessToken(userId, role).token();
  }

  private static void assertUnauthorized(MvcTestResult result, String code) {
    assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
  }
}
