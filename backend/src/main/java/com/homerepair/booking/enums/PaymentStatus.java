package com.homerepair.booking.enums;

/**
 * Payment state prepared for the payment module. This phase never collects money and never sets
 * {@link #PAID}.
 */
public enum PaymentStatus {
  /** Nothing is payable yet. */
  NOT_DUE,
  /** The final amount is fixed and waits for payment. */
  PENDING,
  /** The booking ended without anything to pay. */
  NOT_REQUIRED,
  /** Reserved for the payment module. */
  PAID
}
