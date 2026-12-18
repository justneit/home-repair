package com.homerepair.booking.enums;

/** Who performed a booking action. */
public enum ActorRole {
  CUSTOMER,
  WORKER,
  /** Migrations and automatic changes. */
  SYSTEM,
  /** An administrator resolving a dispute or a payment. */
  ADMIN
}
