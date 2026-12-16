package com.homerepair.booking.service;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.repository.BookingRepository;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.quotation.event.QuotationAccepted;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Creates the confirmed booking of an accepted quotation inside the accepting transaction, so
 * acceptance and booking creation succeed or fail together. The worker profile is already locked by
 * the acceptance, which serializes the schedule check per worker. {@code uk_bookings_quotation} and
 * {@code uk_bookings_active_request} additionally rule out duplicate bookings.
 */
@Component
class BookingCreationListener {

  private final BusinessNotifications notifications;
  private final BookingRepository bookings;
  private final WorkerSchedule schedule;

  BookingCreationListener(
      BusinessNotifications notifications, BookingRepository bookings, WorkerSchedule schedule) {
    this.notifications = notifications;
    this.bookings = bookings;
    this.schedule = schedule;
  }

  @EventListener
  void onAccepted(QuotationAccepted event) {
    Quotation quotation = event.quotation();
    if (schedule.conflicts(
        quotation.getWorker().getId(),
        quotation.getAppointmentDate(),
        quotation.getAppointmentTime(),
        quotation.getDurationMinutes(),
        null)) {
      throw new ApiException(ErrorCode.BOOKING_SCHEDULE_CONFLICT);
    }
    Booking booking =
        bookings.save(Booking.confirm(quotation, Actor.customer(event.actor()), event.at()));
    notifications.bookingCreated(booking, event.actor().getId(), event.at());
  }
}
