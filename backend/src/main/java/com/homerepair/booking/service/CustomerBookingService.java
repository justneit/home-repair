package com.homerepair.booking.service;

import com.homerepair.booking.dto.BookingForms;
import com.homerepair.booking.dto.BookingResponses.CustomerView;
import com.homerepair.booking.dto.BookingResponses.WorkerContact;
import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.entity.CompletionPhoto;
import com.homerepair.booking.enums.ActorRole;
import com.homerepair.booking.enums.ClosureReason;
import com.homerepair.booking.repository.BookingRepository;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.customer.service.CustomerAccountAccess;
import com.homerepair.quotation.dto.QuotationResponses.WorkerInfo;
import com.homerepair.quotation.service.WorkerEligibility;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicerequest.repository.ServiceRequestRepository;
import com.homerepair.user.entity.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer side of bookings. The owner comes from the access token; bookings of other customers
 * behave as if they did not exist (404). Every change locks the request row, then the booking row.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CustomerBookingService {

  /** A private completion photo. */
  public record PhotoContent(byte[] content, String contentType, String filename) {}

  private final CustomerAccountAccess accounts;
  private final ServiceRequestRepository requests;
  private final BookingRepository bookings;
  private final BookingWorkflow workflow;
  private final BookingPhotos photos;
  private final WorkerEligibility eligibility;

  public CustomerBookingService(
      CustomerAccountAccess accounts,
      ServiceRequestRepository requests,
      BookingRepository bookings,
      BookingWorkflow workflow,
      BookingPhotos photos,
      WorkerEligibility eligibility) {
    this.accounts = accounts;
    this.requests = requests;
    this.bookings = bookings;
    this.workflow = workflow;
    this.photos = photos;
    this.eligibility = eligibility;
  }

  /** All bookings of an own request, newest first (earlier ones were cancelled by the worker). */
  @Transactional(readOnly = true)
  public List<CustomerView> listForRequest(AuthenticatedUser principal, Long requestId) {
    User owner = accounts.read(principal);
    requests
        .findByIdAndCustomerId(requestId, owner.getId())
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    return bookings.findByRequestIdAndCustomerIdOrderByIdDesc(requestId, owner.getId()).stream()
        .map(this::view)
        .toList();
  }

  @Transactional(readOnly = true)
  public CustomerView get(AuthenticatedUser principal, Long id) {
    User owner = accounts.read(principal);
    return view(
        bookings
            .findByIdAndCustomerId(id, owner.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND)));
  }

  public CustomerView cancel(AuthenticatedUser principal, Long id, String reason) {
    return change(
        principal, id, (booking, actor, now) -> booking.cancel(reason.strip(), actor, now));
  }

  public CustomerView requestContact(AuthenticatedUser principal, Long id) {
    return change(principal, id, (booking, actor, now) -> booking.requestContact(actor, now));
  }

  public CustomerView reportNoShow(AuthenticatedUser principal, Long id, String reason) {
    return change(
        principal, id, (booking, actor, now) -> booking.reportNoShow(reason.strip(), actor, now));
  }

  /** Declines the repair after the inspection; an agreed inspection fee becomes payable. */
  public CustomerView decline(AuthenticatedUser principal, Long id, String reason) {
    return change(
        principal,
        id,
        (booking, actor, now) ->
            booking.terminate(ClosureReason.CUSTOMER_DECLINED, reason.strip(), actor, now));
  }

  public CustomerView approveAdjustment(AuthenticatedUser principal, Long id, Long adjustmentId) {
    return change(
        principal,
        id,
        (booking, actor, now) -> booking.approveAdjustment(adjustmentId, actor, now));
  }

  public CustomerView rejectAdjustment(
      AuthenticatedUser principal, Long id, Long adjustmentId, String note) {
    return change(
        principal,
        id,
        (booking, actor, now) ->
            booking.rejectAdjustment(adjustmentId, BookingWorkflow.clean(note), actor, now));
  }

  public CustomerView proposeReschedule(
      AuthenticatedUser principal, Long id, BookingForms.Reschedule form) {
    return change(
        principal,
        id,
        (booking, actor, now) -> {
          var time = form.time().truncatedTo(ChronoUnit.MINUTES);
          workflow.validateAppointment(booking, form.date(), time);
          booking.proposeReschedule(form.date(), time, form.reason().strip(), actor, now);
        });
  }

  public CustomerView acceptReschedule(AuthenticatedUser principal, Long id, Long rescheduleId) {
    return change(
        principal,
        id,
        (booking, actor, now) -> workflow.acceptReschedule(booking, rescheduleId, actor, now));
  }

  public CustomerView rejectReschedule(
      AuthenticatedUser principal, Long id, Long rescheduleId, String note) {
    return change(
        principal,
        id,
        (booking, actor, now) ->
            booking.rejectReschedule(rescheduleId, BookingWorkflow.clean(note), actor, now));
  }

  public CustomerView withdrawReschedule(AuthenticatedUser principal, Long id, Long rescheduleId) {
    return change(
        principal,
        id,
        (booking, actor, now) -> booking.withdrawReschedule(rescheduleId, actor, now));
  }

  /** Confirms the repair results: AWAITING_PAYMENT with the final payable amount. */
  public CustomerView confirmCompletion(AuthenticatedUser principal, Long id) {
    return change(principal, id, (booking, actor, now) -> booking.confirmCompletion(actor, now));
  }

  public CustomerView reportIssue(AuthenticatedUser principal, Long id, String reason) {
    return change(
        principal, id, (booking, actor, now) -> booking.reportIssue(reason.strip(), actor, now));
  }

  public CustomerView dispute(AuthenticatedUser principal, Long id, String reason) {
    return change(
        principal, id, (booking, actor, now) -> booking.openDispute(reason.strip(), actor, now));
  }

  @Transactional(readOnly = true)
  public PhotoContent photo(AuthenticatedUser principal, Long id, Long photoId) {
    User owner = accounts.read(principal);
    Booking booking =
        bookings
            .findByIdAndCustomerId(id, owner.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    CompletionPhoto photo = findPhoto(booking, photoId);
    return new PhotoContent(photos.read(photo), photo.getContentType(), filename(photo));
  }

  @Transactional(readOnly = true)
  public PhotoContent evidence(AuthenticatedUser principal, Long id, Long adjustmentId) {
    var owner = accounts.read(principal);
    var item =
        bookings.findByIdAndCustomerId(id, owner.getId()).stream()
            .flatMap(booking -> booking.getAdjustments().stream())
            .filter(a -> a.getId().equals(adjustmentId) && a.getEvidenceKey() != null)
            .findFirst()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    return new PhotoContent(
        photos.readEvidence(item.getEvidenceKey()),
        item.getEvidenceType(),
        "hien-trang-" + adjustmentId);
  }

  static CompletionPhoto findPhoto(Booking booking, Long photoId) {
    return booking.getReports().stream()
        .flatMap(report -> report.getPhotos().stream())
        .filter(photo -> photo.getId().equals(photoId))
        .findFirst()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  static String filename(CompletionPhoto photo) {
    String type = photo.getContentType();
    return "anh-hoan-thanh-%d.%s"
        .formatted(photo.getId(), type.substring(type.indexOf('/') + 1).replace("jpeg", "jpg"));
  }

  private interface Change {
    void apply(Booking booking, Actor actor, Instant now);
  }

  private CustomerView change(AuthenticatedUser principal, Long id, Change change) {
    User owner = accounts.read(principal);
    Long requestId =
        bookings
            .findRequestIdForCustomer(id, owner.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    Actor actor = Actor.customer(owner);
    return view(
        workflow.change(requestId, id, actor, (booking, now) -> change.apply(booking, actor, now)));
  }

  private CustomerView view(Booking booking) {
    var worker = eligibility.of(booking.getWorker());
    return CustomerView.of(
        booking,
        new WorkerContact(WorkerInfo.of(worker), worker.user().getPhoneNumber()),
        booking.operationsFor(ActorRole.CUSTOMER, workflow.now()));
  }
}
