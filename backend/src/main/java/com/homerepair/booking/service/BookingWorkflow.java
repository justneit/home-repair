package com.homerepair.booking.service;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.event.BookingChanged;
import com.homerepair.booking.repository.BookingRepository;
import com.homerepair.chat.ChatBusinessEvents;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.enums.ServiceRequestAction;
import com.homerepair.servicerequest.enums.ServiceRequestStatus;
import com.homerepair.servicerequest.repository.ServiceRequestRepository;
import com.homerepair.worker.repository.WorkerProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.function.BiConsumer;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Shared steps of customer and worker booking changes: locking (request row, then booking row, then
 * the worker profile for schedule changes), appointment validation and keeping the request status
 * in sync with the booking.
 */
@Component
class BookingWorkflow {

  static final int MAX_APPOINTMENT_DAYS = 60;

  private final ChatBusinessEvents chat;
  private final BusinessNotifications notifications;
  private final ServiceRequestRepository requests;
  private final BookingRepository bookings;
  private final WorkerProfileRepository profiles;
  private final WorkerSchedule schedule;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  BookingWorkflow(
      ChatBusinessEvents chat,
      BusinessNotifications notifications,
      ServiceRequestRepository requests,
      BookingRepository bookings,
      WorkerProfileRepository profiles,
      WorkerSchedule schedule,
      ApplicationEventPublisher events,
      Clock clock) {
    this.chat = chat;
    this.notifications = notifications;
    this.requests = requests;
    this.bookings = bookings;
    this.profiles = profiles;
    this.schedule = schedule;
    this.events = events;
    this.clock = clock;
  }

  Clock clock() {
    return clock;
  }

  Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }

  /**
   * Locks the request and the booking, applies {@code change}, then synchronizes the request
   * status. The booking id was already checked against the caller (customer or worker).
   */
  Booking change(Long requestId, Long bookingId, Actor actor, BiConsumer<Booking, Instant> change) {
    requests.findByIdForUpdate(requestId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    Booking booking =
        bookings
            .findByIdForUpdate(bookingId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    Instant now = now();
    var previousStatus = booking.getStatus();
    int previousPrice = booking.getPriceVersion();
    int previousEvents = booking.getEvents().size();
    booking.expirePendingReschedule(now);
    change.accept(booking, now);
    sync(booking, actor, now);
    bookings.flush(); // assigns ids to new history entries
    // Finance (reservations, invoices) reacts in this transaction and may veto by throwing.
    events.publishEvent(new BookingChanged(booking, previousStatus, previousPrice, now));
    if (previousStatus != BookingStatus.COMPLETED
        && booking.getStatus() == BookingStatus.COMPLETED) {
      notifications.serviceCompleted(booking, actor.user() == null ? 0 : actor.user().getId(), now);
    } else if (booking.getEvents().size() > previousEvents) {
      // One action may also append entries for proposal housekeeping.
      for (var event : booking.getEvents().subList(previousEvents, booking.getEvents().size())) {
        if (event == booking.getEvents().getLast()
            || event.getAction() == com.homerepair.booking.enums.BookingAction.RESCHEDULE_EXPIRED)
          notifications.bookingEvent(booking, event);
      }
    }
    chat.bookingChanged(booking.getCustomer().getId(), booking.getWorker().getUser().getId());
    return booking;
  }

  /** Locks the request row, then the booking row, without changing anything. */
  Booking lock(Long requestId, Long bookingId) {
    requests.findByIdForUpdate(requestId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    return bookings
        .findByIdForUpdate(bookingId)
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  /** Rejects appointments in the past, too far ahead, or overlapping the worker's schedule. */
  void validateAppointment(Booking booking, LocalDate date, LocalTime time) {
    LocalDateTime local = LocalDateTime.now(clock.withZone(Booking.VIETNAM));
    if (LocalDateTime.of(date, time).isBefore(local.plusMinutes(30))) {
      throw invalid("Vui lòng đặt lịch trước ít nhất 30 phút.");
    }
    if (date.isAfter(local.toLocalDate().plusDays(MAX_APPOINTMENT_DAYS))) {
      throw invalid("Chỉ có thể hẹn trong vòng " + MAX_APPOINTMENT_DAYS + " ngày tới.");
    }
    if (schedule.conflicts(
        booking.getWorker().getId(), date, time, booking.getDurationMinutes(), booking.getId())) {
      throw new ApiException(ErrorCode.BOOKING_SCHEDULE_CONFLICT);
    }
  }

  /** Accepts a pending reschedule after re-checking the schedule under the worker profile lock. */
  void acceptReschedule(Booking booking, Long rescheduleId, Actor actor, Instant now) {
    var reschedule = booking.pendingRescheduleFromOtherParty(rescheduleId, actor);
    profiles.findByIdForUpdate(booking.getWorker().getId());
    validateAppointment(booking, reschedule.getProposedDate(), reschedule.getProposedTime());
    booking.acceptReschedule(rescheduleId, actor, now);
  }

  private static void sync(Booking booking, Actor actor, Instant now) {
    ServiceRequest request = booking.getRequest();
    ServiceRequestStatus target = booking.requestStatus();
    if (target == request.getStatus()) {
      return;
    }
    ServiceRequestAction action =
        switch (target) {
          case IN_PROGRESS -> ServiceRequestAction.SERVICE_STARTED;
          case AWAITING_PAYMENT -> ServiceRequestAction.WORK_CONFIRMED;
          case CANCELLED, WORKER_CANCELLED -> ServiceRequestAction.BOOKING_CANCELLED;
          case TERMINATED -> ServiceRequestAction.SERVICE_TERMINATED;
          case DISPUTED -> ServiceRequestAction.DISPUTE_OPENED;
          case COMPLETED -> ServiceRequestAction.COMPLETED;
          default -> throw new IllegalStateException("Unexpected request status " + target);
        };
    request.syncWithBooking(target, action, booking.getClosureNote(), actor.user(), now);
  }

  static String clean(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static ApiException invalid(String message) {
    return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("date", message));
  }
}
