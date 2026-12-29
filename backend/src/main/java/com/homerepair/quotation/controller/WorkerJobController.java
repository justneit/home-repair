package com.homerepair.quotation.controller;

import com.homerepair.common.response.ErrorResponse;
import com.homerepair.common.response.PageResponse;
import com.homerepair.quotation.dto.JobResponses.Eligibility;
import com.homerepair.quotation.dto.JobResponses.JobDetail;
import com.homerepair.quotation.dto.JobResponses.JobSummary;
import com.homerepair.quotation.dto.QuotationForm;
import com.homerepair.quotation.dto.QuotationResponses.WorkerDetail;
import com.homerepair.quotation.enums.JobSort;
import com.homerepair.quotation.enums.QuotedFilter;
import com.homerepair.quotation.service.JobDiscoveryService;
import com.homerepair.quotation.service.JobDiscoveryService.JobFilter;
import com.homerepair.quotation.service.WorkerQuotationService;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicerequest.enums.ScheduleType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/worker/jobs")
@SecurityRequirement(name = "bearerAuth")
@Tag(
    name = "Worker jobs",
    description =
        "Open requests matching the approved worker's categories and service areas. Customer"
            + " identity, contact and exact address are never included before selection.")
public class WorkerJobController {

  private final JobDiscoveryService jobs;
  private final WorkerQuotationService quotations;

  public WorkerJobController(JobDiscoveryService jobs, WorkerQuotationService quotations) {
    this.jobs = jobs;
    this.quotations = quotations;
  }

  @GetMapping("/eligibility")
  @Operation(summary = "Whether the worker currently receives jobs, with matching categories/areas")
  public Eligibility eligibility(@AuthenticationPrincipal AuthenticatedUser principal) {
    return jobs.eligibility(principal);
  }

  @GetMapping
  @Operation(
      summary = "Matching open requests",
      description =
          "Empty while the worker is unavailable or has no active categories or structured"
              + " service areas (see /eligibility).")
  public PageResponse<JobSummary> list(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam(name = "q", required = false) String query,
      @RequestParam(required = false) Long categoryId,
      @RequestParam(required = false) ScheduleType scheduleType,
      @RequestParam(required = false) String provinceCode,
      @RequestParam(defaultValue = "ALL") QuotedFilter quoted,
      @RequestParam(defaultValue = "RECOMMENDED") JobSort sort,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int size) {
    return jobs.list(
        principal,
        new JobFilter(query, categoryId, scheduleType, provinceCode, quoted, sort),
        page,
        size);
  }

  @GetMapping("/{id}")
  @Operation(summary = "Job details (matching open requests, or requests the worker quoted)")
  public JobDetail get(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return jobs.get(principal, id);
  }

  @GetMapping("/{id}/attachments/{attachmentId}")
  @Operation(
      summary = "A request photo (videos only for the assigned worker), never cached",
      description = "Served without the customer's original file name.")
  public ResponseEntity<byte[]> attachment(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @PathVariable Long attachmentId) {
    var file = jobs.attachment(principal, id, attachmentId);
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

  @PostMapping("/{id}/quotations")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Send a quotation for a matching open request")
  @ApiResponse(responseCode = "201", description = "Quotation submitted (status SUBMITTED)")
  @ApiResponse(
      responseCode = "400",
      description = "VALIDATION_ERROR",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "403",
      description = "WORKER_UNAVAILABLE",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "404",
      description = "NOT_FOUND (missing, or not matching the worker)",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "409",
      description = "QUOTATION_ALREADY_SUBMITTED or SERVICE_REQUEST_STATUS_CONFLICT",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public WorkerDetail submit(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody QuotationForm form) {
    return quotations.submit(principal, id, form);
  }
}
