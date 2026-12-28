package com.homerepair.booking.enums;

/** Entries of a booking's history. */
public enum BookingAction {
  CREATED,
  DEPARTED,
  CONTACT_REQUESTED,
  CHECKED_IN,
  ARRIVED,
  WORK_STARTED,
  ADJUSTMENT_PROPOSED,
  ADJUSTMENT_APPROVED,
  ADJUSTMENT_REJECTED,
  ADJUSTMENT_WITHDRAWN,
  RESCHEDULE_PROPOSED,
  RESCHEDULE_ACCEPTED,
  RESCHEDULE_REJECTED,
  RESCHEDULE_WITHDRAWN,
  RESCHEDULE_EXPIRED,
  COMPLETION_SUBMITTED,
  COMPLETION_CONFIRMED,
  ISSUE_REPORTED,
  CANCELLED,
  NO_SHOW_REPORTED,
  TERMINATED,
  DISPUTE_OPENED,
  /** The verified payment (online or cash) completed the booking. */
  PAYMENT_COMPLETED,
  /** An administrator resolved a dispute and fixed the final amount. */
  DISPUTE_RESOLVED,
  /** The final amount was changed by a payment dispute resolution. */
  SETTLEMENT_REVISED,
  /** Nothing is payable after a dispute resolution; no payment transaction is created. */
  PAYMENT_WAIVED,
  /** An administrator cancelled the booking before execution, with a reason. */
  ADMIN_CANCELLED,
  /** A dispute decision lets the worker continue or correct the service. */
  SERVICE_RESUMED
}
