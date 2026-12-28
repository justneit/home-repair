package com.homerepair.servicerequest.enums;

import java.util.Map;
import java.util.Set;

/**
 * Lifecycle of a service request. After a quotation is accepted, the request status follows its
 * booking (see {@code com.homerepair.booking.enums.BookingStatus#requestStatus}), so customers see
 * one consistent status on their request list.
 */
public enum ServiceRequestStatus {
  /** Published and visible for matching; workers may send quotations. */
  OPEN,
  EXPIRED,
  /** A quotation was accepted and its booking is confirmed; the worker has not set out yet. */
  ASSIGNED,
  /** The worker is on the way, on site, repairing, or waiting for the customer's confirmation. */
  IN_PROGRESS,
  /** The customer confirmed the repair; the final amount waits for payment (future module). */
  AWAITING_PAYMENT,
  /** Paid and settled. Reserved for the payment module. */
  COMPLETED,
  /**
   * The worker cancelled (or did not show up) before starting. The customer may reopen the request
   * for new quotations or cancel it.
   */
  WORKER_CANCELLED,
  /** Withdrawn by the customer (or ended by a no-show of the customer). Terminal. */
  CANCELLED,
  /** The service was stopped after inspection (unable to repair, declined). Terminal. */
  TERMINATED,
  /** A party opened a dispute; resolved outside the system for now. */
  DISPUTED;

  private static final Map<ServiceRequestStatus, Set<ServiceRequestStatus>> TRANSITIONS =
      Map.of(
          OPEN, Set.of(ASSIGNED, CANCELLED, EXPIRED),
          EXPIRED, Set.of(OPEN),
          ASSIGNED, Set.of(IN_PROGRESS, CANCELLED, WORKER_CANCELLED),
          IN_PROGRESS, Set.of(AWAITING_PAYMENT, CANCELLED, WORKER_CANCELLED, TERMINATED, DISPUTED),
          AWAITING_PAYMENT, Set.of(COMPLETED),
          COMPLETED, Set.of(),
          WORKER_CANCELLED, Set.of(OPEN, CANCELLED),
          CANCELLED, Set.of(),
          TERMINATED, Set.of(),
          DISPUTED, Set.of(AWAITING_PAYMENT, COMPLETED, IN_PROGRESS, TERMINATED));

  public boolean canTransitionTo(ServiceRequestStatus target) {
    return TRANSITIONS.get(this).contains(target);
  }

  /** Whether the customer may still change what they asked for (if no quotation is active). */
  public boolean isEditableByCustomer() {
    return this == OPEN;
  }

  /** Whether workers may discover the request and send or change quotations. */
  public boolean isOpenForQuotations() {
    return this == OPEN;
  }

  /**
   * Whether the request itself can be cancelled. Booked requests are cancelled through their
   * booking, so the booking and the request change together.
   */
  public boolean isCancellableByCustomer() {
    return this == OPEN || this == WORKER_CANCELLED;
  }
}
