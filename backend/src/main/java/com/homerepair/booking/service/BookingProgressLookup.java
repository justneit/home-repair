package com.homerepair.booking.service;

import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.enums.ActorRole;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.repository.BookingRepository;
import com.homerepair.servicerequest.service.RequestProgressLookup;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Latest booking per request for the customer's request list. {@code actionRequired} flags bookings
 * waiting for the customer: a price adjustment or worker reschedule to answer, or repair results to
 * review.
 */
@Component
class BookingProgressLookup implements RequestProgressLookup {

  private final BookingRepository bookings;

  BookingProgressLookup(BookingRepository bookings) {
    this.bookings = bookings;
  }

  @Override
  @Transactional(readOnly = true)
  public Map<Long, Progress> latestFor(Collection<Long> requestIds) {
    Map<Long, Progress> result = new HashMap<>();
    for (Booking booking : bookings.findByRequestIds(requestIds)) {
      result.computeIfAbsent(booking.getRequest().getId(), id -> progress(booking));
    }
    return result;
  }

  private static Progress progress(Booking booking) {
    boolean actionRequired =
        booking.getPaymentStatus() == com.homerepair.booking.enums.PaymentStatus.PENDING
            || booking.getStatus() == BookingStatus.AWAITING_CONFIRMATION
            || booking.pendingAdjustment().isPresent()
            || booking
                .pendingReschedule()
                .filter(reschedule -> reschedule.getProposedByRole() == ActorRole.WORKER)
                .isPresent();
    return new Progress(
        booking.getId(),
        booking.getStatus().name(),
        booking.getAppointmentDate(),
        booking.getAppointmentTime(),
        actionRequired);
  }
}
