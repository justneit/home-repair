package com.homerepair.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Used when no SMTP server is configured: nothing is sent. With {@code app.mail.log-codes=true}
 * (dev profile only) the verification code is written to the log so registration can be tested
 * locally; otherwise only the recipient is logged.
 */
public class LoggingEmailSender implements EmailSender {

  private static final Logger log = LoggerFactory.getLogger(LoggingEmailSender.class);

  private final boolean logCodes;

  public LoggingEmailSender(boolean logCodes) {
    this.logCodes = logCodes;
  }

  @Override
  public void send(EmailMessage message) {
    if (logCodes && message.verificationCode() != null) {
      log.warn(
          "MAIL_HOST is not configured; email NOT sent. DEV verification code for {}: {}",
          message.to(),
          message.verificationCode());
    } else {
      log.warn("MAIL_HOST is not configured; email to {} was NOT sent", message.to());
    }
  }
}
