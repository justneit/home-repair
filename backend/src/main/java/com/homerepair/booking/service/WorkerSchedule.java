package com.homerepair.booking.service;

import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.repository.BookingRepository;
import com.homerepair.booking.repository.BookingRepository.Reservation;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import org.springframework.stereotype.Component;

/**
 * Checks a worker's confirmed appointments for overlaps. A booking reserves the worker from its
 * start for its estimated duration while it is confirmed or being carried out. Callers that create
 * or move a booking lock the worker profile first, so two overlapping appointments cannot be
 * confirmed concurrently.
 */
@Component
public class WorkerSchedule {

  private final BookingRepository bookings;

  public WorkerSchedule(BookingRepository bookings) {
    this.bookings = bookings;
  }

  private static final Duration BUFFER = Duration.ofMinutes(15);

  public List<Reservation> reservations(Collection<Long> workers) {
    return workers.isEmpty()
        ? List.of()
        : bookings.reservations(workers, BookingStatus.BLOCKING_SCHEDULE);
  }

  public static boolean overlaps(Reservation slot, Instant start, int minutes) {
    return slot.startsAt().isBefore(start.plus(Duration.ofMinutes(minutes)).plus(BUFFER))
        && slot.endsAt().isAfter(start.minus(BUFFER));
  }

  /** Whether [date time, + minutes) overlaps another reserving booking of the worker. */
  public boolean conflicts(
      Long workerProfileId, LocalDate date, LocalTime time, int minutes, Long excludeBookingId) {
    Instant start = Booking.instantOf(date, time);
    return bookings.existsOverlapping(
        workerProfileId,
        BookingStatus.BLOCKING_SCHEDULE,
        start.minus(BUFFER),
        start.plus(Duration.ofMinutes(minutes)).plus(BUFFER),
        excludeBookingId);
  }
}
