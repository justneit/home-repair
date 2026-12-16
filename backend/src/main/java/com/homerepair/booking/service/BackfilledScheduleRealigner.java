package com.homerepair.booking.service;

import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.repository.BookingRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Completes the SQL backfill of bookings for quotations accepted before the booking module existed
 * (V20261205100100). The migration copies the appointment, but the UTC start/end used for overlap
 * checks must be derived from the date and time as the application reads them, so it is recomputed
 * here. Idempotent: bookings that are already aligned are left untouched.
 */
@Slf4j
@Component
public class BackfilledScheduleRealigner implements ApplicationRunner {

  private final BookingRepository bookings;

  public BackfilledScheduleRealigner(BookingRepository bookings) {
    this.bookings = bookings;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    realign();
  }

  /** Returns the number of realigned bookings. */
  @Transactional
  public int realign() {
    int changed = 0;
    for (Booking booking : bookings.findBackfilled()) {
      if (booking.realignSchedule()) {
        changed++;
      }
    }
    if (changed > 0) {
      log.info("Realigned the schedule of {} backfilled booking(s)", changed);
    }
    return changed;
  }
}
