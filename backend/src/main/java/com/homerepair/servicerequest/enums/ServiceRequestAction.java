package com.homerepair.servicerequest.enums;

/** Entries of a service request's activity history. */
public enum ServiceRequestAction {
  CREATED,
  EXPIRED,
  UPDATED,
  CANCELLED,
  /** The customer accepted a quotation and the worker was assigned (booking confirmed). */
  WORKER_ASSIGNED,
  /** The worker set out; the service is being carried out. */
  SERVICE_STARTED,
  /** The customer confirmed the repair results; payment is due. */
  WORK_CONFIRMED,
  /** The booking was cancelled (by either party or after a no-show). */
  BOOKING_CANCELLED,
  /** The service was stopped after inspection. */
  SERVICE_TERMINATED,
  DISPUTE_OPENED,
  /** Reopened for new quotations after the worker cancelled. */
  REOPENED,
  /** Payment settled (payment module). */
  COMPLETED
}
