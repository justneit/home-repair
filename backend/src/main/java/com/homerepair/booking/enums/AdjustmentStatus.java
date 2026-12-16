package com.homerepair.booking.enums;

public enum AdjustmentStatus {
  /** Waiting for the customer; additional work may not be carried out. */
  PENDING,
  /** Approved by the customer; the booking price was replaced. */
  APPROVED,
  REJECTED,
  /** Withdrawn by the worker (e.g. to continue under the existing agreement). */
  WITHDRAWN,
  /** Closed because the booking ended. */
  CANCELLED
}
