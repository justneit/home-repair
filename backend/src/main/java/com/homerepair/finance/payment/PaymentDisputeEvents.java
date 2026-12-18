package com.homerepair.finance.payment;

/** Published synchronously inside the transaction of a payment dispute change. */
public final class PaymentDisputeEvents {

  private PaymentDisputeEvents() {}

  public record Opened(
      long disputeId, long bookingId, long userId, String role, String stage, String reason) {}

  public record Resolved(
      long disputeId, long bookingId, long adminId, String outcome, String note) {}
}
