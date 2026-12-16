package com.homerepair.auth;

import static com.homerepair.support.TestAuthConfig.FakeGoogleTokenVerifier.token;
import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.support.AbstractIntegrationTest;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class GoogleLoginIntegrationTest extends AbstractIntegrationTest {

  private static final String GOOGLE_TOKEN = token("g-123", "Lan@Gmail.com", true, "Tran Thi Lan");

  @Autowired private UserService userService;

  @Test
  void firstSignInAsksToCompleteRegistrationWithoutCreatingAnything() {
    MvcTestResult result = googleLogin(GOOGLE_TOKEN);

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.result").isEqualTo("REGISTRATION_REQUIRED");
    assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("lan@gmail.com");
    assertThat(result).bodyJson().extractingPath("$.fullName").isEqualTo("Tran Thi Lan");
    assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isZero();
  }

  @Test
  void registersPasswordlessCustomerAndSignsInAgainWithGoogle() {
    MvcTestResult registered = googleRegister(GOOGLE_TOKEN, "Tran Thi Lan", "0987 654 321");

    assertThat(registered).hasStatusOk();
    assertThat(registered).bodyJson().extractingPath("$.user.role").isEqualTo("CUSTOMER");
    assertThat(registered).bodyJson().extractingPath("$.user.email").isEqualTo("lan@gmail.com");
    assertThat(refreshCookieValue(registered)).isNotBlank();
    assertThat(
            jdbc.queryForMap(
                "SELECT google_subject, password_hash FROM users WHERE email = 'lan@gmail.com'"))
        .containsEntry("google_subject", "g-123")
        .containsEntry("password_hash", null);

    MvcTestResult again = googleLogin(GOOGLE_TOKEN);
    assertThat(again).bodyJson().extractingPath("$.result").isEqualTo("SIGNED_IN");
    assertThat(again).bodyJson().hasPath("$.auth.accessToken");
    assertThat(refreshCookieValue(again)).isNotBlank();

    assertThat(login("lan@gmail.com", "AnyPassword123"))
        .as("Google-only accounts cannot log in with a password")
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("INVALID_CREDENTIALS");
    assertThat(googleRegister(GOOGLE_TOKEN, "Tran Thi Lan", "0911111111"))
        .hasStatus(HttpStatus.CONFLICT);
  }

  @Test
  void linksAnExistingCustomerWithTheSameEmail() {
    register("lan@gmail.com", "0901234567", "CUSTOMER");

    MvcTestResult result = googleLogin(GOOGLE_TOKEN);

    assertThat(result).bodyJson().extractingPath("$.result").isEqualTo("SIGNED_IN");
    assertThat(
            jdbc.queryForObject(
                "SELECT google_subject FROM users WHERE email = 'lan@gmail.com'", String.class))
        .isEqualTo("g-123");
    assertThat(login("lan@gmail.com", PASSWORD)).as("password login still works").hasStatusOk();
    assertThat(googleLogin(token("g-other", "lan@gmail.com", true, "Lan")))
        .as("another Google account with the same email is refused")
        .hasStatus(HttpStatus.FORBIDDEN);
  }

  @Test
  void isOnlyForActiveCustomers() {
    userService.createUser("Admin", "boss@gmail.com", "0900000000", PASSWORD, Role.ADMIN);
    userService.createUser("Tho", "tho@gmail.com", "0911111111", PASSWORD, Role.WORKER);
    register("off@gmail.com", "0922222222", "CUSTOMER");
    jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE email = 'off@gmail.com'");

    for (String email : new String[] {"boss@gmail.com", "tho@gmail.com"}) {
      MvcTestResult result = googleLogin(token("g-" + email, email, true, "X"));
      assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
      assertThat(result)
          .bodyJson()
          .extractingPath("$.code")
          .isEqualTo("GOOGLE_ACCOUNT_NOT_ALLOWED");
    }
    assertThat(googleLogin(token("g-off", "off@gmail.com", true, "X")))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("ACCOUNT_SUSPENDED");
  }

  @Test
  void rejectsInvalidTokensAndUnverifiedGoogleEmails() {
    for (String idToken :
        new String[] {"forged", token("g-1", "someone@gmail.com", false, "Unverified")}) {
      MvcTestResult result = googleLogin(idToken);
      assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("GOOGLE_TOKEN_INVALID");
    }
  }

  @Test
  void requiresTrustedOrigin() {
    MvcTestResult result =
        mvc.post()
            .uri("/api/v1/auth/google")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"idToken\":\"" + GOOGLE_TOKEN + "\"}")
            .exchange();

    assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
  }

  private MvcTestResult googleLogin(String idToken) {
    return post("/api/v1/auth/google")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"idToken\":\"" + idToken + "\"}")
        .exchange();
  }

  private MvcTestResult googleRegister(String idToken, String fullName, String phone) {
    return post("/api/v1/auth/google/register")
        .contentType(MediaType.APPLICATION_JSON)
        .content(
            """
            {"idToken":"%s","fullName":"%s","phoneNumber":"%s"}
            """
                .formatted(idToken, fullName, phone))
        .exchange();
  }
}
