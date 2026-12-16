package com.homerepair.mail;

import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Chooses SMTP delivery when {@code MAIL_HOST} is set, otherwise the log-only sender. */
@Configuration
public class MailConfig {

  private static final Logger log = LoggerFactory.getLogger(MailConfig.class);
  private static final String TIMEOUT_MILLIS = "10000";

  @Bean
  EmailSender emailSender(MailProperties properties) {
    if (!properties.configured()) {
      log.warn("MAIL_HOST is not configured: verification emails will not be delivered");
      return new LoggingEmailSender(properties.logCodes());
    }
    JavaMailSenderImpl sender = new JavaMailSenderImpl();
    sender.setHost(properties.host());
    sender.setPort(properties.port());
    sender.setUsername(properties.username());
    sender.setPassword(properties.password());
    sender.setDefaultEncoding("UTF-8");
    Properties javaMail = sender.getJavaMailProperties();
    javaMail.put("mail.smtp.auth", "true");
    javaMail.put("mail.smtp.starttls.enable", "true");
    javaMail.put("mail.smtp.starttls.required", "true");
    javaMail.put("mail.smtp.connectiontimeout", TIMEOUT_MILLIS);
    javaMail.put("mail.smtp.timeout", TIMEOUT_MILLIS);
    javaMail.put("mail.smtp.writetimeout", TIMEOUT_MILLIS);
    return new SmtpEmailSender(sender, properties);
  }
}
