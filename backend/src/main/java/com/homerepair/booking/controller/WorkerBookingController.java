package com.homerepair.booking.controller;

import com.homerepair.booking.dto.BookingForms;
import com.homerepair.booking.dto.BookingResponses.WorkerOverview;
import com.homerepair.booking.dto.BookingResponses.WorkerSummary;
import com.homerepair.booking.dto.BookingResponses.WorkerView;
import com.homerepair.booking.enums.BookingScope;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.service.WorkerBookingService;
import com.homerepair.booking.service.WorkerBookingService.BookingFilter;
import com.homerepair.common.response.ErrorResponse;
import com.homerepair.common.response.PageResponse;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Encoding;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/worker/bookings")
@SecurityRequirement(name = "bearerAuth")
@Tag(
    name = "Worker bookings",
    description =
        "Schedule and service execution of the assigned (approved) worker. Unavailable workers"
            + " keep access to their existing bookings.")
@ApiResponse(
    responseCode = "409",
    description =
        "BOOKING_STATUS_CONFLICT, BOOKING_SCHEDULE_CONFLICT, BOOKING_ADJUSTMENT_PENDING,"
            + " BOOKING_RESCHEDULE_PENDING or BOOKING_ACTION_TOO_EARLY",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
public class WorkerBookingController {

  private final WorkerBookingService service;

  public WorkerBookingController(WorkerBookingService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(
      summary = "The worker's bookings",
      description =
          "scope UPCOMING/ACTIVE/HISTORY/ALL; status (repeatable) narrows it; q matches the"
              + " request title or customer name; from/to (yyyy-MM-dd, inclusive, ≤ 62 days)"
              + " select a calendar range. Upcoming/active soonest first, history latest first.")
  public PageResponse<WorkerSummary> list(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam(defaultValue = "ALL") BookingScope scope,
      @RequestParam(required = false) List<BookingStatus> status,
      @RequestParam(name = "q", required = false) String query,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.list(principal, new BookingFilter(scope, status, query, from, to), page, size);
  }

  @GetMapping("/overview")
  @Operation(summary = "Number of upcoming, active and past bookings, and today's appointments")
  public WorkerOverview overview(@AuthenticationPrincipal AuthenticatedUser principal) {
    return service.overview(principal);
  }

  @GetMapping("/{id}")
  @Operation(
      summary = "Booking details",
      description =
          "Includes the customer's exact address and contact (hidden after a cancellation), the"
              + " approved price with estimated earnings, history and the available actions.")
  public WorkerView get(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return service.get(principal, id);
  }

  @PostMapping("/{id}/depart")
  @Operation(summary = "CONFIRMED → ON_THE_WAY (not while a reschedule is pending)")
  public WorkerView depart(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return service.depart(principal, id);
  }

  public record Arrival(@jakarta.validation.constraints.NotBlank String code) {}

  @PostMapping("/{id}/arrive")
  @Operation(
      summary = "Request a code without a body, then submit the customer code to confirm arrival")
  public WorkerView arrive(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody(required = false) Arrival body) {
    return service.arrive(principal, id, body == null ? null : body.code());
  }

  @PostMapping("/{id}/start")
  @Operation(summary = "ARRIVED → IN_PROGRESS under the approved price (no pending adjustment)")
  public WorkerView start(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return service.startWork(principal, id);
  }

  @PostMapping(path = "/{id}/adjustments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public WorkerView proposeWithEvidence(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestPart("data") BookingForms.Adjustment data,
      @RequestPart("evidence") MultipartFile evidence) {
    return service.proposeAdjustment(principal, id, data, evidence);
  }

  @PostMapping(path = "/{id}/adjustments", consumes = MediaType.APPLICATION_JSON_VALUE)
  @Operation(
      summary = "Propose a revised price after inspection (ARRIVED or IN_PROGRESS)",
      description = "Applied only after the customer approves; work is blocked while pending.")
  public WorkerView proposeAdjustment(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Adjustment body) {
    return service.proposeAdjustment(principal, id, body, null);
  }

  @PostMapping("/{id}/adjustments/{adjustmentId}/withdraw")
  @Operation(summary = "Withdraw the pending adjustment and continue under the existing price")
  public WorkerView withdrawAdjustment(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long adjustmentId) {
    return service.withdrawAdjustment(principal, id, adjustmentId);
  }

  @PostMapping("/{id}/reschedules")
  @Operation(
      summary =
          "Propose an appointment before departure or for a repair follow-up; the customer must accept it")
  public WorkerView proposeReschedule(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Reschedule body) {
    return service.proposeReschedule(principal, id, body);
  }

  @PostMapping("/{id}/reschedules/{rescheduleId}/accept")
  @Operation(summary = "Accept the customer's proposed appointment (schedule conflicts checked)")
  public WorkerView acceptReschedule(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long rescheduleId) {
    return service.acceptReschedule(principal, id, rescheduleId);
  }

  @PostMapping("/{id}/reschedules/{rescheduleId}/reject")
  @Operation(summary = "Reject the customer's proposed appointment")
  public WorkerView rejectReschedule(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long rescheduleId,
      @Valid @RequestBody(required = false) BookingForms.Decision body) {
    return service.rejectReschedule(principal, id, rescheduleId, body == null ? null : body.note());
  }

  @PostMapping("/{id}/reschedules/{rescheduleId}/withdraw")
  @Operation(summary = "Withdraw the worker's own pending proposal")
  public WorkerView withdrawReschedule(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long rescheduleId) {
    return service.withdrawReschedule(principal, id, rescheduleId);
  }

  @PostMapping(path = "/{id}/completion", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(
      summary = "Submit the repair results (IN_PROGRESS → AWAITING_CONFIRMATION)",
      description =
          "multipart/form-data with the JSON part 'data' and up to 6 'beforePhotos' and 6"
              + " 'afterPhotos' (JPEG/PNG/WEBP, max. 5 MB each, stored without metadata).",
      requestBody =
          @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                      encoding =
                          @Encoding(
                              name = "data",
                              contentType = MediaType.APPLICATION_JSON_VALUE))))
  public WorkerView submitCompletion(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestPart("data") BookingForms.Completion data,
      @RequestPart(name = "beforePhotos", required = false) List<MultipartFile> beforePhotos,
      @RequestPart(name = "afterPhotos", required = false) List<MultipartFile> afterPhotos) {
    return service.submitCompletion(principal, id, data, beforePhotos, afterPhotos);
  }

  @PostMapping("/{id}/cancel")
  @Operation(
      summary = "Cancel before the work starts (CONFIRMED or ON_THE_WAY)",
      description = "The request becomes WORKER_CANCELLED; the customer may reopen it.")
  public WorkerView cancel(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Reason body) {
    return service.cancel(principal, id, body.reason());
  }

  @PostMapping("/{id}/request-contact")
  public WorkerView requestContact(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return service.requestContact(principal, id);
  }

  @PostMapping("/{id}/no-show")
  @Operation(
      summary = "Report customer absence after 15 minutes past both check-in and appointment time")
  public WorkerView reportNoShow(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Reason body) {
    return service.reportNoShow(principal, id, body.reason());
  }

  @PostMapping("/{id}/terminate")
  @Operation(
      summary = "Stop the service after inspection (ARRIVED or IN_PROGRESS)",
      description =
          "type UNABLE_TO_REPAIR (no fee) or ADJUSTMENT_REJECTED (after the customer rejected the"
              + " latest adjustment; no inspection fee).")
  public WorkerView terminate(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Termination body) {
    return service.terminate(principal, id, body);
  }

  @PostMapping("/{id}/dispute")
  @Operation(summary = "Open a dispute (ARRIVED, IN_PROGRESS, AWAITING_CONFIRMATION)")
  public WorkerView dispute(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody BookingForms.Reason body) {
    return service.dispute(principal, id, body.reason());
  }

  @GetMapping("/{id}/photos/{photoId}")
  @Operation(summary = "A completion photo (assigned worker only, never cached)")
  public ResponseEntity<byte[]> photo(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long photoId) {
    return PhotoResponses.of(service.photo(principal, id, photoId));
  }
}
