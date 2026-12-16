package com.homerepair.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Outgoing email ({@code app.mail.*}). For Gmail: host {@code smtp.gmail.com}, port 587, the Gmail
 * address as username and a Google <em>App Password</em> (not the account password).
 *
 * @param host SMTP host ({@code MAIL_HOST}); when blank no email is sent (see {@link
 *     LoggingEmailSender})
 * @param port SMTP port with STARTTLS ({@code MAIL_PORT})
 * @param username SMTP username ({@code MAIL_USERNAME})
 * @param password SMTP password or app password ({@code MAIL_PASSWORD})
 * @param from sender address ({@code MAIL_FROM}); defaults to the username
 * @param fromName sender display name
 * @param logCodes whether the log-only sender may write verification codes to the log (dev only)
 */
@ConfigurationProperties("app.mail")
public record MailProperties(
    String host,
    int port,
    String username,
    String password,
    String from,
    String fromName,
    boolean logCodes) {

  public boolean configured() {
    return host != null && !host.isBlank();
  }

  public String senderAddress() {
    return from == null || from.isBlank() ? username : from;
  }

  @Override
  public String toString() {
    return "MailProperties[host=" + host + ", port=" + port + ", username=" + username + "]";
  }
}
