package com.homerepair.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.auth.service.RefreshTokenCookieService;
import com.homerepair.support.TestAuthConfig.CapturingEmailSender;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Base class for tests against the isolated MySQL test database (see application-test.yml). Every
 * test starts with empty auth tables.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestAuthConfig.class)
public abstract class AbstractIntegrationTest {

  protected static final String TRUSTED_ORIGIN = "http://localhost:5173";
  protected static final String PASSWORD = "ExamplePassword123";
  private static final Pattern REFRESH_COOKIE =
      Pattern.compile(RefreshTokenCookieService.COOKIE_NAME + "=([^;]*)");

  @Autowired protected MockMvcTester mvc;
  @Autowired protected JdbcTemplate jdbc;
  @Autowired protected CapturingEmailSender emailSender;
  @Autowired protected com.homerepair.settings.SystemSettings systemSettings;

  /** Verification tokens obtained in this test, reused because failed registrations return them. */
  private final Map<String, String> verificationTokens = new HashMap<>();

  @BeforeEach
  void cleanTestDatabase() {
    String database = jdbc.queryForObject("SELECT DATABASE()", String.class);
    assertThat(database)
        .as("integration tests must only run against a *_test database")
        .endsWith("_test");
    jdbc.update("DELETE FROM in_app_notifications");
    jdbc.update("DELETE FROM matching_history");
    jdbc.update("DELETE FROM matching_policies WHERE version > 1");
    // Administration tables (Phase 12), children first.
    for (String table :
        java.util.List.of(
            "dispute_case_attachments",
            "dispute_case_entries",
            "user_account_actions",
            "dispute_cases",
            "admin_audit_logs",
            "system_setting_changes",
            "system_settings")) jdbc.update("DELETE FROM " + table);
    for (String table :
        java.util.List.of("review_reports", "review_events", "review_photos", "booking_reviews"))
      jdbc.update("DELETE FROM " + table);
    // Finance tables, children first. The seeded default policy (no creator) stays.
    for (String table :
        new String[] {
          "finance_audit_logs",
          "payment_provider_events",
          "refunds",
          "payment_disputes",
          "withdrawal_requests",
          "worker_bank_accounts",
          "deposit_refunds",
          "worker_earnings",
          "cash_payments",
          "payment_transactions",
          "wallet_deposits",
          "worker_debts",
          "commission_reservations",
          "ledger_postings",
          "ledger_transactions",
          "booking_invoices",
          "worker_wallets"
        }) {
      jdbc.update("DELETE FROM " + table);
    }
    jdbc.update("DELETE FROM finance_policies WHERE created_by_id IS NOT NULL");
    jdbc.update("DELETE FROM chat_conversations");
    jdbc.update("DELETE FROM chat_dispute_resolutions");
    jdbc.update("DELETE FROM chat_send_limits");
    jdbc.update("DELETE FROM booking_completion_photos");
    jdbc.update("DELETE FROM booking_completion_reports");
    jdbc.update("DELETE FROM booking_reschedules");
    jdbc.update("DELETE FROM booking_adjustments");
    jdbc.update("DELETE FROM booking_events");
    jdbc.update("DELETE FROM bookings");
    jdbc.update(
        "UPDATE service_requests SET accepted_quotation_id = NULL, assigned_worker_profile_id = NULL");
    jdbc.update("DELETE FROM quotation_events");
    jdbc.update("DELETE FROM quotations");
    jdbc.update("DELETE FROM service_request_events");
    jdbc.update("DELETE FROM service_request_attachments");
    jdbc.update("DELETE FROM service_requests");
    jdbc.update(
        "UPDATE worker_profiles SET current_application_id = NULL, approved_application_id = NULL");
    jdbc.update("DELETE FROM worker_verification_events");
    jdbc.update("DELETE FROM worker_ekyc_checks");
    jdbc.update("DELETE FROM worker_verification_documents");
    jdbc.update("DELETE FROM worker_application_service_areas");
    jdbc.update("DELETE FROM worker_application_categories");
    jdbc.update("DELETE FROM worker_verification_applications");
    jdbc.update("DELETE FROM worker_profiles");
    jdbc.update("DELETE FROM email_verifications");
    jdbc.update("DELETE FROM refresh_tokens");
    jdbc.update("DELETE FROM users");
    // Seeded categories (migration) stay; categories created by tests are removed.
    jdbc.update("DELETE FROM service_categories WHERE name LIKE 'Test %'");
    jdbc.update("UPDATE service_categories SET active = TRUE");
    systemSettings.clearCache();
    emailSender.reset();
  }

  /** POST from the trusted frontend origin. */
  protected MockMvcRequestBuilder post(String uri) {
    return mvc.post().uri(uri).header(HttpHeaders.ORIGIN, TRUSTED_ORIGIN);
  }

  /** Registers through the real flow: email code, verification token, then registration. */
  protected MvcTestResult register(String email, String phone, String role) {
    return post("/api/v1/auth/register")
        .contentType(MediaType.APPLICATION_JSON)
        .content(
            """
            {"fullName":"Nguyen Van A","email":"%s","phoneNumber":"%s","password":"%s",
             "role":"%s","emailVerificationToken":"%s"}
            """
                .formatted(email, phone, PASSWORD, role, emailVerificationToken(email)))
        .exchange();
  }

  protected MvcTestResult sendCode(String email) {
    return post("/api/v1/auth/email-verification/send")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"%s\"}".formatted(email))
        .exchange();
  }

  protected MvcTestResult verifyCode(String email, String code) {
    return post("/api/v1/auth/email-verification/verify")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"email\":\"%s\",\"code\":\"%s\"}".formatted(email, code))
        .exchange();
  }

  /**
   * A token for the email, or a placeholder if no code could be sent (e.g. the email is already
   * registered), so tests can still exercise the registration endpoint's own checks.
   */
  protected String emailVerificationToken(String rawEmail) {
    String email = rawEmail.trim().toLowerCase(java.util.Locale.ROOT);
    return verificationTokens.computeIfAbsent(
        email,
        key -> {
          if (sendCode(key).getResponse().getStatus() != 200) {
            return "not-verified";
          }
          return json(verifyCode(key, emailSender.lastCode(key)), "$.verificationToken");
        });
  }

  /** Adds a verification token for the JSON body's "email" to a registration JSON object. */
  protected String withEmailVerification(String json) {
    String email = JsonPath.read(json, "$.email");
    return json.trim()
        .replaceFirst(
            "}$", ",\"emailVerificationToken\":\"" + emailVerificationToken(email) + "\"}");
  }

  protected MvcTestResult login(String email, String password) {
    return post("/api/v1/auth/login")
        .contentType(MediaType.APPLICATION_JSON)
        .content(
            """
            {"email":"%s","password":"%s"}
            """
                .formatted(email, password))
        .exchange();
  }

  protected MvcTestResult refresh(String refreshToken) {
    MockMvcRequestBuilder request = post("/api/v1/auth/refresh");
    if (refreshToken != null) {
      request.cookie(new Cookie(RefreshTokenCookieService.COOKIE_NAME, refreshToken));
    }
    return request.exchange();
  }

  protected static String refreshCookieValue(MvcTestResult result) {
    String header = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
    assertThat(header).as("Set-Cookie header").isNotNull();
    Matcher matcher = REFRESH_COOKIE.matcher(header);
    assertThat(matcher.find()).isTrue();
    return matcher.group(1);
  }

  protected static String accessToken(MvcTestResult result) {
    return json(result, "$.accessToken");
  }

  protected static <T> T json(MvcTestResult result, String path) {
    try {
      return JsonPath.read(result.getResponse().getContentAsString(), path);
    } catch (java.io.UnsupportedEncodingException ex) {
      throw new IllegalStateException(ex);
    }
  }

  protected static String bearer(String token) {
    return "Bearer " + token;
  }
}
