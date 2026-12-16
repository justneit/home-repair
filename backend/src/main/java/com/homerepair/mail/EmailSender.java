package com.homerepair.mail;

/** Sends transactional emails. */
public interface EmailSender {

  /**
   * Sends one email.
   *
   * @throws EmailDeliveryException if the message could not be handed to the mail server
   */
  void send(EmailMessage message);

  /**
   * @param verificationCode the one-time code contained in the message, if any; only used by the
   *     development log sender
   */
  record EmailMessage(String to, String subject, String text, String verificationCode) {

    @Override
    public String toString() {
      return "EmailMessage[to=" + to + ", subject=" + subject + "]";
    }
  }

  class EmailDeliveryException extends RuntimeException {
    public EmailDeliveryException(String message, Throwable cause) {
      super(message, cause);
    }
  }
}
