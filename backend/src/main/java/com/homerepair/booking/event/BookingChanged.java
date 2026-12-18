package com.homerepair.booking.event;

import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.enums.BookingStatus;
import java.time.Instant;

/**
 * Published synchronously inside the transaction after a booking was created or changed and
 * flushed. Listeners (finance) may veto the change by throwing. {@code previousStatus} is {@code
 * null} for a booking that was just created.
 *
 * @param previousPriceVersion the approved price version before the change
 */
public record BookingChanged(
    Booking booking, BookingStatus previousStatus, int previousPriceVersion, Instant at) {

  public boolean created() {
    return previousStatus == null;
  }

  public boolean statusChanged() {
    return previousStatus != booking.getStatus();
  }

  public boolean priceChanged() {
    return previousStatus != null && previousPriceVersion != booking.getPriceVersion();
  }
}
