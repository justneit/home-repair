package com.homerepair.servicerequest.controller;

import com.homerepair.common.response.ErrorResponse;
import com.homerepair.common.response.PageResponse;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicerequest.dto.CancelServiceRequest;
import com.homerepair.servicerequest.dto.ServiceRequestForm;
import com.homerepair.servicerequest.dto.ServiceRequestResponses.Detail;
import com.homerepair.servicerequest.dto.ServiceRequestResponses.Summary;
import com.homerepair.servicerequest.enums.ServiceRequestStatus;
import com.homerepair.servicerequest.service.ServiceRequestService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Encoding;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/customer/service-requests")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Customer service requests", description = "Repair requests of the signed-in customer")
public class CustomerServiceRequestController {

  private static final String FORM_DESCRIPTION =
      "multipart/form-data with the JSON part 'data' (application/json) and up to 6 'attachments'"
          + " in total per request: photos (JPEG/PNG/WEBP, max. 5 MB each, stored without"
          + " metadata) and at most one video (MP4/MOV/WEBM, max. 20 MB).";

  private final ServiceRequestService service;

  public CustomerServiceRequestController(ServiceRequestService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(
      summary = "The customer's requests, newest first, optionally filtered",
      description =
          "status may be repeated (status=IN_PROGRESS&status=DISPUTED); each summary carries the"
              + " latest booking's progress once a worker was chosen.")
  public PageResponse<Summary> list(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam(required = false) List<ServiceRequestStatus> status,
      @RequestParam(name = "q", required = false) String query,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int size) {
    return service.list(principal, status, query, page, size);
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(
      summary = "Publish a service request (free)",
      description =
          FORM_DESCRIPTION
              + " Requires clientRequestId and addressId. Resubmitting the same clientRequestId"
              + " returns the existing request with 200 instead of creating a duplicate.",
      requestBody =
          @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                      encoding =
                          @Encoding(
                              name = "data",
                              contentType = MediaType.APPLICATION_JSON_VALUE))))
  @ApiResponse(responseCode = "201", description = "Request published with status OPEN")
  @ApiResponse(responseCode = "200", description = "Already published from this draft")
  @ApiResponse(
      responseCode = "400",
      description = "VALIDATION_ERROR (fieldErrors name the invalid fields or 'attachments')",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "413",
      description = "FILE_TOO_LARGE",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public ResponseEntity<Detail> create(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestPart("data") ServiceRequestForm data,
      @RequestPart(name = "attachments", required = false) List<MultipartFile> attachments) {
    var publication = service.create(principal, data, attachments);
    return ResponseEntity.status(publication.created() ? HttpStatus.CREATED : HttpStatus.OK)
        .body(publication.request());
  }

  @GetMapping("/{id}")
  @Operation(summary = "Request details with attachments and activity history")
  public Detail get(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return service.get(principal, id);
  }

  @PutMapping(path = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(
      summary = "Edit an OPEN request",
      description =
          FORM_DESCRIPTION
              + " addressId null keeps the current address snapshot; removedAttachmentIds"
              + " lists existing attachments to delete. New attachments are added.",
      requestBody =
          @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                      encoding =
                          @Encoding(
                              name = "data",
                              contentType = MediaType.APPLICATION_JSON_VALUE))))
  @ApiResponse(
      responseCode = "409",
      description = "SERVICE_REQUEST_STATUS_CONFLICT (the request is no longer editable)",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public Detail update(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestPart("data") ServiceRequestForm data,
      @RequestPart(name = "attachments", required = false) List<MultipartFile> attachments) {
    return service.update(principal, id, data, attachments);
  }

  public record Reopen(java.time.LocalDateTime preferredAt) {}

  @PostMapping("/{id}/reopen")
  @Operation(
      summary = "Reopen a request whose worker cancelled before starting",
      description =
          "WORKER_CANCELLED → OPEN. The previously accepted quotation is closed"
              + " (BOOKING_CANCELLED); bookings and quotations stay in the history.")
  @ApiResponse(
      responseCode = "409",
      description = "SERVICE_REQUEST_STATUS_CONFLICT",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public Detail reopen(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @RequestBody(required = false) Reopen form) {
    return service.reopen(principal, id, form == null ? null : form.preferredAt());
  }

  @PostMapping("/{id}/cancel")
  @Operation(
      summary = "Cancel an OPEN request (or one whose worker cancelled); history is kept",
      description = "Booked requests are cancelled through their booking.")
  @ApiResponse(
      responseCode = "409",
      description = "SERVICE_REQUEST_STATUS_CONFLICT (already cancelled)",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public Detail cancel(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody CancelServiceRequest request) {
    return service.cancel(principal, id, request.reason());
  }

  @GetMapping("/{id}/attachments/{attachmentId}")
  @Operation(summary = "A private attachment (owner only, never cached)")
  public ResponseEntity<byte[]> attachment(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long attachmentId) {
    var file = service.attachment(principal, id, attachmentId);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.contentType()))
        .contentLength(file.content().length)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.inline()
                .filename(file.filename(), StandardCharsets.UTF_8)
                .build()
                .toString())
        .cacheControl(CacheControl.noStore().cachePrivate())
        .header("X-Content-Type-Options", "nosniff")
        .header("Content-Security-Policy", "default-src 'none'; sandbox")
        .body(file.content());
  }
}
