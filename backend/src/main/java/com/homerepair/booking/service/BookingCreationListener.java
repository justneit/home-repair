package com.homerepair.booking.service;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.event.BookingChanged;
import com.homerepair.booking.repository.BookingRepository;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.finance.policy.FinancePolicyService;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.quotation.event.QuotationAccepted;
import org.springframework.context.ApplicationEventPublisher;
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
  private final FinancePolicyService policies;
  private final ApplicationEventPublisher events;

  BookingCreationListener(
      BusinessNotifications notifications,
      BookingRepository bookings,
      WorkerSchedule schedule,
      FinancePolicyService policies,
      ApplicationEventPublisher events) {
    this.notifications = notifications;
    this.bookings = bookings;
    this.schedule = schedule;
    this.policies = policies;
    this.events = events;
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
    // The commission rate in force at confirmation is preserved for the whole booking.
    int rate = policies.current().commissionRateBps();
    Booking booking =
        bookings.save(Booking.confirm(quotation, rate, Actor.customer(event.actor()), event.at()));
    bookings.flush();
    // Finance re-validates the worker's financial eligibility and reserves the commission; a
    // restriction rolls the whole acceptance back.
    events.publishEvent(new BookingChanged(booking, null, booking.getPriceVersion(), event.at()));
    notifications.bookingCreated(booking, event.actor().getId(), event.at());
  }
}
