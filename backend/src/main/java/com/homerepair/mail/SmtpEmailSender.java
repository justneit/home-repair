package com.homerepair.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/** Sends plain-text UTF-8 emails through SMTP (e.g. Gmail). */
public class SmtpEmailSender implements EmailSender {

  private final JavaMailSender mailSender;
  private final MailProperties properties;

  public SmtpEmailSender(JavaMailSender mailSender, MailProperties properties) {
    this.mailSender = mailSender;
    this.properties = properties;
  }

  @Override
  public void send(EmailMessage message) {
    try {
      MimeMessage mime = mailSender.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(mime, StandardCharsets.UTF_8.name());
      helper.setFrom(properties.senderAddress(), properties.fromName());
      helper.setTo(message.to());
      helper.setSubject(message.subject());
      helper.setText(message.text(), false);
      mailSender.send(mime);
    } catch (MailException | MessagingException | UnsupportedEncodingException ex) {
      throw new EmailDeliveryException("Could not send email to " + message.to(), ex);
    }
  }
}
