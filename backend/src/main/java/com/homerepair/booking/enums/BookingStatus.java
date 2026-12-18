package com.homerepair.booking.enums;

import com.homerepair.servicerequest.enums.ServiceRequestStatus;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/** Lifecycle of a booking (service execution). */
public enum BookingStatus {
  /** Created when the customer accepted the quotation; no further worker confirmation needed. */
  CONFIRMED,
  /** The worker is travelling to the customer. */
  ON_THE_WAY,
  /** The worker has arrived and can inspect the problem (and propose a price adjustment). */
  ARRIVED,
  /** Repair work has started under the currently approved price. */
  IN_PROGRESS,
  /** The worker submitted the repair results; waiting for the customer. */
  AWAITING_CONFIRMATION,
  /** The customer confirmed the results; the final amount is due (payment module). */
  AWAITING_PAYMENT,
  /** Paid (verified online or cash payment) or nothing payable after a resolution. */
  COMPLETED,
  /** Cancelled before the work started, or ended by a no-show. See the closure reason. */
  CANCELLED,
  /** Stopped after inspection (unable to repair, adjustment rejected, customer declined). */
  TERMINATED,
  /** A party opened a dispute; an administrator resolves it with a final amount (finance). */
  DISPUTED;

  private static final Map<BookingStatus, Set<BookingStatus>> TRANSITIONS =
      Map.of(
          CONFIRMED, EnumSet.of(ON_THE_WAY, CANCELLED),
          ON_THE_WAY, EnumSet.of(ARRIVED, CANCELLED),
          ARRIVED, EnumSet.of(IN_PROGRESS, CANCELLED, TERMINATED, DISPUTED),
          IN_PROGRESS, EnumSet.of(AWAITING_CONFIRMATION, TERMINATED, DISPUTED),
          AWAITING_CONFIRMATION, EnumSet.of(AWAITING_PAYMENT, IN_PROGRESS, DISPUTED),
          AWAITING_PAYMENT, EnumSet.of(COMPLETED),
          COMPLETED, EnumSet.noneOf(BookingStatus.class),
          CANCELLED, EnumSet.noneOf(BookingStatus.class),
          TERMINATED, EnumSet.noneOf(BookingStatus.class),
          DISPUTED, EnumSet.of(AWAITING_PAYMENT, COMPLETED, ARRIVED, IN_PROGRESS, TERMINATED));

  /** Statuses in which the worker's time is reserved; new appointments may not overlap them. */
  public static final Set<BookingStatus> BLOCKING_SCHEDULE =
      EnumSet.of(CONFIRMED, ON_THE_WAY, ARRIVED, IN_PROGRESS);

  /** Upcoming appointments (worker scope). */
  public static final Set<BookingStatus> UPCOMING = EnumSet.of(CONFIRMED);

  /** Jobs being carried out (worker scope). */
  public static final Set<BookingStatus> ACTIVE =
      EnumSet.of(ON_THE_WAY, ARRIVED, IN_PROGRESS, AWAITING_CONFIRMATION);

  /** Finished or stopped jobs (worker scope). */
  public static final Set<BookingStatus> HISTORY =
      EnumSet.of(AWAITING_PAYMENT, COMPLETED, CANCELLED, TERMINATED, DISPUTED);

  public boolean canTransitionTo(BookingStatus target) {
    return TRANSITIONS.get(this).contains(target);
  }

  /** Before the worker set out or while travelling: the booking can still be cancelled. */
  public boolean isBeforeExecution() {
    return this == CONFIRMED || this == ON_THE_WAY;
  }

  public boolean isClosed() {
    return this == CANCELLED || this == TERMINATED || this == DISPUTED || this == COMPLETED;
  }

  /**
   * The request status that corresponds to this booking status. CANCELLED depends on who cancelled
   * and is decided by the booking ({@code Booking#requestStatus}).
   */
  public ServiceRequestStatus requestStatus() {
    return switch (this) {
      case CONFIRMED -> ServiceRequestStatus.ASSIGNED;
      case ON_THE_WAY, ARRIVED, IN_PROGRESS, AWAITING_CONFIRMATION ->
          ServiceRequestStatus.IN_PROGRESS;
      case AWAITING_PAYMENT -> ServiceRequestStatus.AWAITING_PAYMENT;
      case COMPLETED -> ServiceRequestStatus.COMPLETED;
      case CANCELLED -> ServiceRequestStatus.CANCELLED;
      case TERMINATED -> ServiceRequestStatus.TERMINATED;
      case DISPUTED -> ServiceRequestStatus.DISPUTED;
    };
  }
}
