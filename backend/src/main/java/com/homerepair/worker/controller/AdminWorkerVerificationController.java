package com.homerepair.worker.controller;

import com.homerepair.common.response.ErrorResponse;
import com.homerepair.common.response.PageResponse;
import com.homerepair.config.OpenApiConfig;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.worker.dto.AdminApplicationDetailResponse;
import com.homerepair.worker.dto.AdminApplicationSummaryResponse;
import com.homerepair.worker.dto.ApproveRequest;
import com.homerepair.worker.dto.ReviewDecisionRequest;
import com.homerepair.worker.enums.VerificationStatus;
import com.homerepair.worker.service.WorkerDocumentService;
import com.homerepair.worker.service.WorkerVerificationReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/worker-verifications")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
@Tag(
    name = "Admin: worker verification",
    description = "Review, approve, reject and revoke worker verification (ADMIN)")
public class AdminWorkerVerificationController {

  private final WorkerVerificationReviewService reviewService;
  private final WorkerDocumentService documentService;

  public AdminWorkerVerificationController(
      WorkerVerificationReviewService reviewService, WorkerDocumentService documentService) {
    this.reviewService = reviewService;
    this.documentService = documentService;
  }

  @GetMapping
  @Operation(summary = "Search the current application of each worker")
  public PageResponse<AdminApplicationSummaryResponse> search(
      @Parameter(description = "PENDING, APPROVED, REJECTED or REVOKED; all when omitted")
          @RequestParam(required = false)
          VerificationStatus status,
      @Parameter(description = "Matches name, email or phone number")
          @RequestParam(name = "q", required = false)
          String query,
      @RequestParam(required = false) Long categoryId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return reviewService.search(status, query, categoryId, page, size);
  }

  @GetMapping("/{applicationId}")
  @Operation(summary = "Application details, documents, other applications and history")
  public AdminApplicationDetailResponse detail(@PathVariable Long applicationId) {
    return reviewService.detail(applicationId);
  }

  @PostMapping("/{applicationId}/approve")
  @Operation(
      summary = "Approve a PENDING application",
      description =
          "If an automated identity check exists and did not pass (or has not finished), a reason"
              + " of at least 5 characters is required. It is only visible to administrators.")
  @ApiResponse(responseCode = "200", description = "Approved")
  @ApiResponse(
      responseCode = "409",
      description = "VERIFICATION_STATUS_CONFLICT",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public AdminApplicationDetailResponse approve(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long applicationId,
      @Valid @RequestBody(required = false) ApproveRequest request) {
    return reviewService.approve(
        applicationId, principal.id(), request == null ? null : request.reason());
  }

  @PostMapping("/{applicationId}/ekyc/retry")
  @Operation(summary = "Run a FAILED automated identity check of a PENDING application again")
  @ApiResponse(responseCode = "200", description = "Queued")
  @ApiResponse(
      responseCode = "409",
      description = "VERIFICATION_STATUS_CONFLICT",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public AdminApplicationDetailResponse retryEkyc(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long applicationId) {
    return reviewService.retryEkyc(applicationId, principal.id());
  }

  @PostMapping("/{applicationId}/reject")
  @Operation(summary = "Reject a PENDING application (reason required)")
  @ApiResponse(responseCode = "200", description = "Rejected")
  @ApiResponse(
      responseCode = "409",
      description = "VERIFICATION_STATUS_CONFLICT",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public AdminApplicationDetailResponse reject(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long applicationId,
      @Valid @RequestBody ReviewDecisionRequest request) {
    return reviewService.reject(applicationId, principal.id(), request.reason());
  }

  @PostMapping("/{applicationId}/revoke")
  @Operation(summary = "Revoke an APPROVED application (reason required)")
  @ApiResponse(responseCode = "200", description = "Revoked")
  @ApiResponse(
      responseCode = "409",
      description = "VERIFICATION_STATUS_CONFLICT",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public AdminApplicationDetailResponse revoke(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long applicationId,
      @Valid @RequestBody ReviewDecisionRequest request) {
    return reviewService.revoke(applicationId, principal.id(), request.reason());
  }

  @GetMapping("/documents/{documentId}")
  @Operation(summary = "Download any verification document")
  public ResponseEntity<byte[]> document(@PathVariable Long documentId) {
    return DocumentResponses.of(documentService.loadForAdmin(documentId));
  }
}
