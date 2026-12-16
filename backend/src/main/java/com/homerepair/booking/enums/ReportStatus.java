package com.homerepair.booking.enums;

public enum ReportStatus {
  /** Waiting for the customer's review. */
  SUBMITTED,
  CONFIRMED,
  /** The customer reported unresolved issues; the worker continues and submits again. */
  ISSUE_REPORTED,
  /** Closed because the booking ended (e.g. dispute). */
  CLOSED
}
