package com.homerepair.quotation.enums;

import org.springframework.data.domain.Sort;

/** Orderings of the worker's job list. */
public enum JobSort {
  RECOMMENDED(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))),
  NEWEST(Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))),
  BUDGET_DESC(
      Sort.by(
          Sort.Order.desc("estimatedBudget"), Sort.Order.desc("createdAt"), Sort.Order.desc("id"))),
  FEWEST_QUOTATIONS(
      Sort.by(
          Sort.Order.asc("activeQuotationCount"),
          Sort.Order.desc("createdAt"),
          Sort.Order.desc("id")));

  private final Sort sort;

  JobSort(Sort sort) {
    this.sort = sort;
  }

  public Sort sort() {
    return sort;
  }
}
