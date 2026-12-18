package com.homerepair.booking.service;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.repository.BookingRepository;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Entry points for the finance module. Every call runs inside the caller's transaction and goes
 * through the normal booking workflow (request lock, booking lock, request sync, history,
 * notifications and the {@code BookingChanged} event).
 */
@Service
@Transactional(propagation = Propagation.MANDATORY)
public class BookingPayments {

  private final BookingRepository bookings;
  private final BookingWorkflow workflow;

  BookingPayments(BookingRepository bookings, BookingWorkflow workflow) {
    this.bookings = bookings;
    this.workflow = workflow;
  }

  /** Locks the request row, then the booking row (the booking lock order) and returns it. */
  public Booking lock(Long bookingId) {
    return workflow.lock(requestId(bookingId), bookingId);
  }

  /** Marks the booking paid after a verified full payment. */
  public Booking completePayment(Long bookingId, Actor actor) {
    return workflow.change(
        requestId(bookingId), bookingId, actor, (b, now) -> b.completePayment(actor, now));
  }

  public Booking reviseSettlement(
      Long bookingId, long labor, long material, boolean inspectionOnly, String note, Actor actor) {
    return workflow.change(
        requestId(bookingId),
        bookingId,
        actor,
        (b, now) -> b.reviseSettlement(labor, material, inspectionOnly, note, actor, now));
  }

  public Booking resolveDispute(
      Long bookingId, long labor, long material, boolean inspectionOnly, String note, Actor actor) {
    return workflow.change(
        requestId(bookingId),
        bookingId,
        actor,
        (b, now) -> b.resolveDispute(labor, material, inspectionOnly, note, actor, now));
  }

  /** Administrative cancellation before execution (see {@code Booking#cancelByAdmin}). */
  public Booking cancelByAdmin(Long bookingId, String reason, Actor actor) {
    return workflow.change(
        requestId(bookingId), bookingId, actor, (b, now) -> b.cancelByAdmin(reason, actor, now));
  }

  public Booking resumeAfterDispute(Long bookingId, String note, Actor actor) {
    return workflow.change(
        requestId(bookingId), bookingId, actor, (b, now) -> b.resumeAfterDispute(note, actor, now));
  }

  public Booking terminateAfterDispute(Long bookingId, String note, Actor actor) {
    return workflow.change(
        requestId(bookingId),
        bookingId,
        actor,
        (b, now) -> b.terminateAfterDispute(note, actor, now));
  }

  /** Opens the booking dispute (service suspended) on behalf of a participant's case. */
  public Booking openDispute(Long bookingId, String reason, Actor actor) {
    return workflow.change(
        requestId(bookingId), bookingId, actor, (b, now) -> b.openDispute(reason, actor, now));
  }

  private Long requestId(Long bookingId) {
    return bookings
        .findById(bookingId)
        .map(b -> b.getRequest().getId())
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }
}
