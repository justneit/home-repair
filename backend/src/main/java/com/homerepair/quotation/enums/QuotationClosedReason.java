package com.homerepair.quotation.enums;

public enum QuotationClosedReason {
  /** The customer accepted another worker's quotation. */
  ANOTHER_ACCEPTED,
  EXPIRED,
  REQUEST_EXPIRED,
  /** The customer declined this quotation without choosing another worker. */
  CUSTOMER_REJECTED,
  /** The customer cancelled the request. */
  REQUEST_CANCELLED,
  /**
   * The accepted quotation is no longer in effect: its worker cancelled the booking and the
   * customer reopened the request. Its content stays unchanged.
   */
  BOOKING_CANCELLED
}
