package com.homerepair.booking.enums;

/** Why a booking ended before (or instead of) a confirmed repair. */
public enum ClosureReason {
  CUSTOMER_CANCELLED,
  WORKER_CANCELLED,
  /** Reported by the worker: the customer was not there. */
  CUSTOMER_NO_SHOW,
  /** Reported by the customer: the worker did not come. The request can be reopened. */
  WORKER_NO_SHOW,
  /** The worker cannot carry out the repair. No inspection fee. */
  UNABLE_TO_REPAIR,
  /** The customer rejected the necessary adjustment; the agreed inspection fee applies. */
  ADJUSTMENT_REJECTED,
  /** The customer declined the repair after the inspection; the agreed inspection fee applies. */
  CUSTOMER_DECLINED,
  DISPUTE;

  /** Whether the request returns to the customer for reopening (the worker did not deliver). */
  public boolean releasesRequest() {
    return this == WORKER_CANCELLED || this == WORKER_NO_SHOW;
  }

  /** Whether the agreed inspection fee becomes payable (the inspection actually happened). */
  public boolean chargesInspectionFee() {
    return this == ADJUSTMENT_REJECTED || this == CUSTOMER_DECLINED;
  }
}
