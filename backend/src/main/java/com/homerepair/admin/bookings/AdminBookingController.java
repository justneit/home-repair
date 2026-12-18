package com.homerepair.admin.bookings;

import com.homerepair.admin.support.AdminAccess;
import com.homerepair.common.response.PageResponse;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Service requests, quotations and bookings for administrators. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminBookingController {

  public record Cancellation(String reason) {}

  private final AdminBookingService service;
  private final AdminAccess access;

  public AdminBookingController(AdminBookingService service, AdminAccess access) {
    this.service = service;
    this.access = access;
  }

  @GetMapping("/service-requests")
  public PageResponse<AdminBookingService.RequestRow> requests(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) Long categoryId,
      @RequestParam(required = false) String province,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    access.require(p);
    return service.requests(q, blank(status), categoryId, blank(province), from, to, page, size);
  }

  @GetMapping("/service-requests/{id}")
  public AdminBookingService.RequestDetail request(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long id) {
    access.require(p);
    return service.request(id);
  }

  @GetMapping("/service-requests/attachments/{attachmentId}")
  public ResponseEntity<byte[]> attachment(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long attachmentId) {
    access.require(p);
    return file(service.requestAttachment(attachmentId));
  }

  @GetMapping("/bookings")
  public PageResponse<AdminBookingService.BookingRow> bookings(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String paymentStatus,
      @RequestParam(required = false) Long categoryId,
      @RequestParam(required = false) String province,
      @RequestParam(defaultValue = "false") boolean disputedOnly,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    access.require(p);
    return service.bookings(
        q,
        blank(status),
        blank(paymentStatus),
        categoryId,
        blank(province),
        disputedOnly,
        from,
        to,
        page,
        size);
  }

  @GetMapping("/bookings/{id}")
  @Operation(
      summary = "Full lifecycle of a booking (quotation, timeline, reports, payment, review)")
  public AdminBookingService.BookingDetail booking(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long id) {
    access.require(p);
    return service.booking(id);
  }

  @PostMapping("/bookings/{id}/cancel")
  @Operation(
      summary = "Cancel a booking before execution",
      description = "Only CONFIRMED or ON_THE_WAY; requires a reason; audited.")
  public AdminBookingService.BookingDetail cancel(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody Cancellation body) {
    return service.cancel(access.require(p), id, body.reason());
  }

  @GetMapping("/bookings/photos/{photoId}")
  public ResponseEntity<byte[]> photo(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long photoId) {
    access.require(p);
    return file(service.completionPhoto(photoId));
  }

  /** Private files: never cached, no sniffing, sandboxed. */
  public static ResponseEntity<byte[]> file(AdminBookingService.FileContent file) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.contentType()))
        .contentLength(file.content().length)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline().filename(file.filename()).build().toString())
        .cacheControl(CacheControl.noStore().cachePrivate())
        .header("X-Content-Type-Options", "nosniff")
        .header("Content-Security-Policy", "default-src 'none'; sandbox")
        .body(file.content());
  }

  static String blank(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
