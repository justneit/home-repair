package com.homerepair.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

class EmailVerificationIntegrationTest extends AbstractIntegrationTest {

  private static final String EMAIL = "new@example.com";

  @Test
  void sendsCodeStoresOnlyItsHashAndIssuesTokenForCorrectCode() {
    MvcTestResult sent = sendCode(" New@Example.com ");

    assertThat(sent).hasStatusOk();
    assertThat(sent).bodyJson().extractingPath("$.email").isEqualTo(EMAIL);
    assertThat(sent).bodyJson().extractingPath("$.expiresInSeconds").isEqualTo(600);
    String code = emailSender.lastCode(EMAIL);
    assertThat(code).matches("\\d{6}");
    String stored = jdbc.queryForObject("SELECT code_hash FROM email_verifications", String.class);
    assertThat(stored).hasSize(64).doesNotContain(code);

    MvcTestResult verified = verifyCode(EMAIL, code);
    assertThat(verified).hasStatusOk();
    assertThat(verified).bodyJson().hasPath("$.verificationToken");
    assertThat(verifyCode(EMAIL, code))
        .as("a code works only once")
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("VERIFICATION_CODE_EXPIRED");
  }

  @Test
  void limitsWrongGuesses() {
    sendCode(EMAIL);
    String code = emailSender.lastCode(EMAIL);
    String wrong = code.equals("000000") ? "111111" : "000000";

    for (int i = 0; i < 4; i++) {
      assertThat(verifyCode(EMAIL, wrong))
          .bodyJson()
          .extractingPath("$.code")
          .isEqualTo("VERIFICATION_CODE_INVALID");
    }
    assertThat(verifyCode(EMAIL, wrong))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
    assertThat(verifyCode(EMAIL, code))
        .as("even the right code is refused after too many attempts")
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("VERIFICATION_CODE_ATTEMPTS_EXCEEDED");
  }

  @Test
  void rejectsExpiredCodes() {
    sendCode(EMAIL);
    jdbc.update(
        "UPDATE email_verifications SET expires_at = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL 1 SECOND)");

    assertThat(verifyCode(EMAIL, emailSender.lastCode(EMAIL)))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("VERIFICATION_CODE_EXPIRED");
  }

  @Test
  void rateLimitsResending() {
    assertThat(sendCode(EMAIL)).hasStatusOk();

    MvcTestResult again = sendCode(EMAIL);
    assertThat(again).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    assertThat(again)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("VERIFICATION_CODE_RATE_LIMITED");
  }

  @Test
  void refusesCodesForRegisteredEmailOrPhone() {
    register("taken@example.com", "0901234567", "CUSTOMER");

    assertThat(sendCode("Taken@example.com")).hasStatus(HttpStatus.CONFLICT);
    MvcTestResult phoneTaken =
        post("/api/v1/auth/email-verification/send")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"free@example.com\",\"phoneNumber\":\"+84901234567\"}")
            .exchange();
    assertThat(phoneTaken)
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("PHONE_NUMBER_ALREADY_EXISTS");
  }

  @Test
  void storesNothingWhenTheEmailCannotBeSent() {
    emailSender.setFailing(true);

    MvcTestResult result = sendCode(EMAIL);

    assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("EMAIL_DELIVERY_FAILED");
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM email_verifications", Integer.class))
        .isZero();
  }

  @Test
  void customerRegistrationRequiresAValidTokenForTheSameEmail() {
    String otherToken = emailVerificationToken("other@example.com");

    assertThat(registerWithToken(EMAIL, "0901234567", null))
        .bodyJson()
        .hasPath("$.fieldErrors.emailVerificationToken");
    for (String token : new String[] {"forged-token", otherToken}) {
      MvcTestResult result = registerWithToken(EMAIL, "0901234567", token);
      assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
      assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("EMAIL_NOT_VERIFIED");
    }
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isZero();
  }

  @Test
  void tokenIsSingleUseButSurvivesAFailedRegistration() {
    register("first@example.com", "0901234567", "CUSTOMER");
    String token = emailVerificationToken(EMAIL);

    MvcTestResult phoneTaken = registerWithToken(EMAIL, "0901234567", token);
    assertThat(phoneTaken).hasStatus(HttpStatus.CONFLICT);

    assertThat(registerWithToken(EMAIL, "0912345678", token)).hasStatus(HttpStatus.CREATED);
    jdbc.update("DELETE FROM users WHERE email = ?", EMAIL);
    assertThat(registerWithToken(EMAIL, "0912345678", token))
        .bodyJson()
        .extractingPath("$.code")
        .isEqualTo("EMAIL_NOT_VERIFIED");
  }

  private MvcTestResult registerWithToken(String email, String phone, String token) {
    String tokenJson = token == null ? "" : ",\"emailVerificationToken\":\"" + token + "\"";
    return post("/api/v1/auth/register")
        .contentType(MediaType.APPLICATION_JSON)
        .content(
            """
            {"fullName":"Nguyen Van B","email":"%s","phoneNumber":"%s","password":"%s",
             "role":"CUSTOMER"%s}
            """
                .formatted(email, phone, PASSWORD, tokenJson))
        .exchange();
  }
}
