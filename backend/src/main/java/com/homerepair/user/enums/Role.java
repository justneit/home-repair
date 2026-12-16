package com.homerepair.user.enums;

import java.util.Set;

/** A user has exactly one role. ADMIN does not inherit CUSTOMER or WORKER permissions. */
public enum Role {
  CUSTOMER,
  WORKER,
  ADMIN;

  /**
   * Roles that may register publicly. CUSTOMER uses the plain registration; WORKER uses worker
   * registration, which requires verification documents.
   */
  public static final Set<Role> SELF_REGISTRABLE = Set.of(CUSTOMER, WORKER);

  /** Spring Security authority name, e.g. {@code ROLE_CUSTOMER}. */
  public String authority() {
    return "ROLE_" + name();
  }
}
