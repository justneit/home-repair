package com.homerepair.booking.enums;

/**
 * Payment state of a booking as seen by the booking module. The finance module owns the invoice,
 * payment attempts and refunds; it sets {@link #PAID} only after a verified payment.
 */
public enum PaymentStatus {
  /** Nothing is payable yet. */
  NOT_DUE,
  /** The final amount is fixed and waits for payment. */
  PENDING,
  /** The booking ended without anything to pay. */
  NOT_REQUIRED,
  /** Verified full payment (VNPay IPN/query or cash confirmed by both parties or an admin). */
  PAID
}
