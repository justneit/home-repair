package com.homerepair.booking.enums;

import java.util.EnumSet;
import java.util.Set;

/** Tabs of the worker's schedule. */
public enum BookingScope {
  UPCOMING(BookingStatus.UPCOMING),
  ACTIVE(BookingStatus.ACTIVE),
  HISTORY(BookingStatus.HISTORY),
  ALL(EnumSet.allOf(BookingStatus.class));

  private final Set<BookingStatus> statuses;

  BookingScope(Set<BookingStatus> statuses) {
    this.statuses = statuses;
  }

  public Set<BookingStatus> statuses() {
    return statuses;
  }
}
