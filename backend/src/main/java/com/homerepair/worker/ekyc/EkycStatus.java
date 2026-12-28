package com.homerepair.worker.ekyc;

public enum EkycStatus {
  QUEUED,
  RUNNING,
  COMPLETED,
  /** The provider could not be used; the administrator reviews by hand or retries. */
  FAILED,
  /** The administrator decided before the check finished. */
  CANCELLED
}
