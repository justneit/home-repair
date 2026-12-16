package com.homerepair.quotation.enums;

/** Lifecycle of a quotation. Only SUBMITTED quotations are active (editable and acceptable). */
public enum QuotationStatus {
  /** Sent by the worker and waiting for the customer's decision. */
  SUBMITTED,
  /** Withdrawn by the worker. The worker may send a new quotation while the request is open. */
  WITHDRAWN,
  /** Accepted by the customer. Immutable: the accepted snapshot for the booking module. */
  ACCEPTED,
  /** Closed by the system, see {@link QuotationClosedReason}. */
  CLOSED;

  public boolean isActive() {
    return this == SUBMITTED;
  }
}
