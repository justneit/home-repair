package com.homerepair.booking.controller;

import com.homerepair.booking.dto.BookingForms;
import com.homerepair.booking.dto.BookingResponses.CustomerView;
import com.homerepair.booking.service.CustomerBookingService;
import com.homerepair.common.response.ErrorResponse;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customer")
@SecurityRequirement(name = "bearerAuth")
@Tag(
    name = "Customer bookings",
    description =
        "Service tracking of the customer's own requests after a quotation was accepted. No"
            + " payment is collected in this phase.")
@ApiResponse(
    responseCode = "409",
    description =
        "BOOKING_STATUS_CONFLICT, BOOKING_SCHEDULE_CONFLICT, BOOKING_ADJUSTMENT_PENDING,"
            + " BOOKING_RESCHEDULE_PENDING or BOOKING_ACTION_TOO_EARLY",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
public class CustomerBookingController {

  private final CustomerBookingService service;

  public CustomerBookingController(CustomerBookingService service) {
    this.service = service;
  }

  @GetMapping("/service-requests/{requestId}/bookings")
  @Operation(
      summary = "Bookings of an own request, newest first",
      description = "Earlier bookings exist when the request was reopened after a cancellation.")
  public List<CustomerView> list(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long requestId) {
    return service.listForRequest(principal, requestId);
  }

  @GetMapping("/bookings/{id}")
  @Operation(summary = "Booking with appointment, prices, worker contact, history and actions")
  public CustomerView get(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return service.get(principal, id);
  }

  @PostMapping("/bookings/{id}/cancel")
  @Operation(summary = "Cancel before the work starts (CONFIRMED or ON_THE_WAY); no fee is charged")
  public CustomerView cancel(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Reason body) {
    return service.cancel(principal, id, body.reason());
  }

  @PostMapping("/bookings/{id}/request-contact")
  public CustomerView requestContact(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return service.requestContact(principal, id);
  }

  @PostMapping("/bookings/{id}/no-show")
  @Operation(
      summary = "Report that the worker did not come",
      description =
          "From 30 minutes after the appointment while the worker has not arrived. The request"
              + " becomes WORKER_CANCELLED and can be reopened.")
  public CustomerView reportNoShow(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Reason body) {
    return service.reportNoShow(principal, id, body.reason());
  }

  @PostMapping("/bookings/{id}/decline")
  @Operation(
      summary = "Decline the repair after the on-site inspection (ARRIVED)",
      description = "TERMINATED; the agreed inspection fee, if any, becomes payable.")
  public CustomerView decline(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Reason body) {
    return service.decline(principal, id, body.reason());
  }

  @PostMapping("/bookings/{id}/adjustments/{adjustmentId}/approve")
  @Operation(summary = "Approve the pending price adjustment; it replaces the agreed price")
  public CustomerView approveAdjustment(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long adjustmentId) {
    return service.approveAdjustment(principal, id, adjustmentId);
  }

  @PostMapping("/bookings/{id}/adjustments/{adjustmentId}/reject")
  @Operation(summary = "Reject the pending price adjustment; the agreed price stays")
  public CustomerView rejectAdjustment(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long adjustmentId,
      @Valid @RequestBody(required = false) BookingForms.Decision body) {
    return service.rejectAdjustment(principal, id, adjustmentId, body == null ? null : body.note());
  }

  @PostMapping("/bookings/{id}/reschedules")
  @Operation(summary = "Propose a new appointment (CONFIRMED); the worker must accept it")
  public CustomerView proposeReschedule(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Reschedule body) {
    return service.proposeReschedule(principal, id, body);
  }

  @PostMapping("/bookings/{id}/reschedules/{rescheduleId}/accept")
  @Operation(summary = "Accept the worker's proposed appointment")
  public CustomerView acceptReschedule(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long rescheduleId) {
    return service.acceptReschedule(principal, id, rescheduleId);
  }

  @PostMapping("/bookings/{id}/reschedules/{rescheduleId}/reject")
  @Operation(summary = "Reject the worker's proposed appointment; the current one stays")
  public CustomerView rejectReschedule(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long rescheduleId,
      @Valid @RequestBody(required = false) BookingForms.Decision body) {
    return service.rejectReschedule(principal, id, rescheduleId, body == null ? null : body.note());
  }

  @PostMapping("/bookings/{id}/reschedules/{rescheduleId}/withdraw")
  @Operation(summary = "Withdraw the customer's own pending proposal")
  public CustomerView withdrawReschedule(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long rescheduleId) {
    return service.withdrawReschedule(principal, id, rescheduleId);
  }

  @PostMapping("/bookings/{id}/completion/confirm")
  @Operation(
      summary = "Confirm the repair results",
      description =
          "AWAITING_PAYMENT with the final payable amount (approved price). Nothing is charged.")
  public CustomerView confirmCompletion(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return service.confirmCompletion(principal, id);
  }

  @PostMapping("/bookings/{id}/completion/report-issue")
  @Operation(summary = "Report unresolved issues; the booking returns to IN_PROGRESS")
  public CustomerView reportIssue(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Reason body) {
    return service.reportIssue(principal, id, body.reason());
  }

  @PostMapping("/bookings/{id}/dispute")
  @Operation(summary = "Open a dispute (ARRIVED, IN_PROGRESS, AWAITING_CONFIRMATION)")
  public CustomerView dispute(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Reason body) {
    return service.dispute(principal, id, body.reason());
  }

  @GetMapping("/bookings/{id}/adjustments/{adjustmentId}/evidence")
  public ResponseEntity<byte[]> evidence(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long adjustmentId) {
    return PhotoResponses.of(service.evidence(principal, id, adjustmentId));
  }

  @GetMapping("/bookings/{id}/photos/{photoId}")
  @Operation(summary = "A completion photo (owner only, never cached)")
  public ResponseEntity<byte[]> photo(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long photoId) {
    return PhotoResponses.of(service.photo(principal, id, photoId));
  }
}
