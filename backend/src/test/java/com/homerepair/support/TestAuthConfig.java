package com.homerepair.support;

import com.homerepair.auth.google.GoogleIdentity;
import com.homerepair.auth.google.GoogleTokenVerifier;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.mail.EmailSender;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Test doubles for the two external systems: the mail server and Google. */
@TestConfiguration
public class TestAuthConfig {

  @Bean
  @Primary
  CapturingEmailSender capturingEmailSender() {
    return new CapturingEmailSender();
  }

  @Bean
  @Primary
  GoogleTokenVerifier fakeGoogleTokenVerifier() {
    return new FakeGoogleTokenVerifier();
  }

  /** Keeps the last verification code per recipient instead of sending email. */
  public static class CapturingEmailSender implements EmailSender {
    private final Map<String, String> codes = new ConcurrentHashMap<>();
    private volatile boolean failing;

    @Override
    public void send(EmailMessage message) {
      if (failing) {
        throw new EmailDeliveryException("SMTP down (test)", null);
      }
      codes.put(message.to(), message.verificationCode());
    }

    public String lastCode(String email) {
      return codes.get(email);
    }

    public void setFailing(boolean failing) {
      this.failing = failing;
    }

    public void reset() {
      codes.clear();
      failing = false;
    }
  }

  /**
   * Accepts fake ID tokens of the form {@code google|<sub>|<email>|<emailVerified>|<name>};
   * anything else is rejected like a forged token.
   */
  public static class FakeGoogleTokenVerifier implements GoogleTokenVerifier {
    @Override
    public GoogleIdentity verify(String idToken) {
      String[] parts = idToken.split("\\|");
      if (parts.length != 5 || !parts[0].equals("google")) {
        throw new ApiException(ErrorCode.GOOGLE_TOKEN_INVALID);
      }
      return new GoogleIdentity(parts[1], parts[2], Boolean.parseBoolean(parts[3]), parts[4]);
    }

    public static String token(String subject, String email, boolean verified, String name) {
      return String.join("|", "google", subject, email, String.valueOf(verified), name);
    }
  }
}
