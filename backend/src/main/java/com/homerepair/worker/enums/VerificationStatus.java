package com.homerepair.worker.enums;

/**
 * Worker verification status. Independent of the account status: an ACTIVE worker can log in in any
 * verification status, but only APPROVED workers may provide services.
 *
 * <p>Applications use the same values except {@link #UNVERIFIED}.
 */
public enum VerificationStatus {
  /** No application submitted yet (e.g. workers registered before verification existed). */
  UNVERIFIED,
  /** Awaiting administrative review. */
  PENDING,
  /** Authorized to provide services. */
  APPROVED,
  /** Application rejected; the worker may correct it and resubmit. */
  REJECTED,
  /** A previous approval was withdrawn; the worker may submit a new application. */
  REVOKED
}
