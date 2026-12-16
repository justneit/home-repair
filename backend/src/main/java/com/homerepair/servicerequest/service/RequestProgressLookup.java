package com.homerepair.servicerequest.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collection;
import java.util.Map;

/**
 * Booking progress shown on the customer's request cards. Implemented by the booking module, so
 * this module does not depend on it.
 */
public interface RequestProgressLookup {

  /** The latest booking of a request: its status and the confirmed appointment (Vietnam time). */
  record Progress(
      Long bookingId,
      String bookingStatus,
      LocalDate appointmentDate,
      LocalTime appointmentTime,
      boolean actionRequired) {}

  /** Progress of the requests that have a booking, keyed by request id. */
  Map<Long, Progress> latestFor(Collection<Long> requestIds);
}
