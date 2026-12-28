package com.homerepair.booking.enums;

public enum RescheduleStatus {
  /** Waiting for the other party. */
  PENDING,
  EXPIRED,
  ACCEPTED,
  REJECTED,
  /** Withdrawn by the proposing party. */
  WITHDRAWN,
  /** Closed because the booking ended. */
  CANCELLED
}
