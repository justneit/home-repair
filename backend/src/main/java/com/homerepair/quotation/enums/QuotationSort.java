package com.homerepair.quotation.enums;

/** Orderings of the quotations a customer received. Accepted quotations always come first. */
public enum QuotationSort {
  /** Lowest estimated total first. */
  PRICE,
  RECOMMENDED,
  RATING,
  DISTANCE,
  EXPERIENCE,
  /** Earliest proposed appointment first. */
  APPOINTMENT,
  /** Most recently submitted first. */
  NEWEST
}
