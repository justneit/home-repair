package com.homerepair.booking.enums;

/**
 * Actions the signed-in party can take on a booking now, returned with every booking so clients do
 * not duplicate the workflow rules. The server re-validates every action.
 */
public enum BookingOperation {
  // Worker
  DEPART,
  ARRIVE,
  START_WORK,
  PROPOSE_ADJUSTMENT,
  WITHDRAW_ADJUSTMENT,
  SUBMIT_COMPLETION,
  REPORT_CUSTOMER_NO_SHOW,
  TERMINATE,
  // Customer
  RESPOND_ADJUSTMENT,
  CONFIRM_COMPLETION,
  REPORT_ISSUE,
  REPORT_WORKER_NO_SHOW,
  DECLINE_REPAIR,
  // Both
  REQUEST_CONTACT,
  PROPOSE_RESCHEDULE,
  RESPOND_RESCHEDULE,
  WITHDRAW_RESCHEDULE,
  CANCEL,
  OPEN_DISPUTE
}
