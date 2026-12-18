package com.homerepair.dispute;

import java.util.Set;

/** What a complaint is about. Who may raise it and whether it affects money depend on the side. */
public enum DisputeCategory {
  LATE_ARRIVAL,
  NO_SHOW,
  POOR_QUALITY,
  INCOMPLETE_SERVICE,
  UNAUTHORIZED_CHARGE,
  PROPERTY_DAMAGE,
  PAYMENT_REFUSAL,
  CASH_PAYMENT,
  REFUND,
  INAPPROPRIATE_BEHAVIOR,
  OTHER;

  private static final Set<DisputeCategory> CUSTOMER_ONLY =
      Set.of(POOR_QUALITY, INCOMPLETE_SERVICE, UNAUTHORIZED_CHARGE, PROPERTY_DAMAGE, REFUND);
  private static final Set<DisputeCategory> WORKER_ONLY = Set.of(PAYMENT_REFUSAL);
  private static final Set<DisputeCategory> CUSTOMER_PAYMENT =
      Set.of(
          POOR_QUALITY,
          INCOMPLETE_SERVICE,
          UNAUTHORIZED_CHARGE,
          PROPERTY_DAMAGE,
          CASH_PAYMENT,
          REFUND);
  private static final Set<DisputeCategory> WORKER_PAYMENT = Set.of(PAYMENT_REFUSAL, CASH_PAYMENT);

  /** Booking statuses in which the category makes sense. */
  private static final Set<String> BEFORE_EXECUTION = Set.of("CONFIRMED", "ON_THE_WAY");

  public boolean openableBy(String role) {
    if (role.equals("CUSTOMER")) return !WORKER_ONLY.contains(this);
    return !CUSTOMER_ONLY.contains(this);
  }

  /** Whether the complaint concerns the payment, so an issued invoice is held while it is open. */
  public boolean affectsPayment(String role) {
    return role.equals("CUSTOMER")
        ? CUSTOMER_PAYMENT.contains(this)
        : WORKER_PAYMENT.contains(this);
  }

  /** Whether the category applies to a booking in the given status. */
  public boolean appliesTo(String bookingStatus) {
    if (BEFORE_EXECUTION.contains(bookingStatus)) {
      return this == LATE_ARRIVAL
          || this == NO_SHOW
          || this == INAPPROPRIATE_BEHAVIOR
          || this == OTHER;
    }
    return switch (this) {
      case PAYMENT_REFUSAL, CASH_PAYMENT ->
          bookingStatus.equals("AWAITING_PAYMENT")
              || bookingStatus.equals("COMPLETED")
              || bookingStatus.equals("TERMINATED");
      case REFUND -> bookingStatus.equals("COMPLETED") || bookingStatus.equals("TERMINATED");
      default -> true;
    };
  }
}
