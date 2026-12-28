package com.homerepair.worker.controller;

import com.homerepair.common.response.ErrorResponse;
import com.homerepair.config.OpenApiConfig;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.worker.dto.ApplicationFiles;
import com.homerepair.worker.dto.WorkerApplicationRequest;
import com.homerepair.worker.dto.WorkerVerificationOverviewResponse;
import com.homerepair.worker.service.WorkerDocumentService;
import com.homerepair.worker.service.WorkerVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Encoding;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Available to every WORKER regardless of verification status. */
@RestController
@RequestMapping("/api/v1/worker/verification")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
@Tag(
    name = "Worker verification",
    description = "The signed-in worker's verification status, application and documents (WORKER)")
public class WorkerVerificationController {

  private final WorkerVerificationService verificationService;
  private final WorkerDocumentService documentService;

  public WorkerVerificationController(
      WorkerVerificationService verificationService, WorkerDocumentService documentService) {
    this.verificationService = verificationService;
    this.documentService = documentService;
  }

  @GetMapping
  @Operation(summary = "Current verification status, latest application and history")
  public WorkerVerificationOverviewResponse overview(
      @AuthenticationPrincipal AuthenticatedUser principal) {
    return verificationService.overview(principal.id());
  }

  @PostMapping(path = "/applications", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(
      summary = "Submit or resubmit a verification application",
      description =
          "Allowed when there is no pending application, including for approved workers. Same parts as worker"
              + " registration; for a resubmission, omitted image parts keep the previous files"
              + " and omitting all certificates keeps the previous certificates.",
      requestBody =
          @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                      encoding =
                          @Encoding(
                              name = "data",
                              contentType = MediaType.APPLICATION_JSON_VALUE))))
  @ApiResponse(responseCode = "200", description = "Submitted; the latest application is PENDING")
  @ApiResponse(
      responseCode = "400",
      description = "VALIDATION_ERROR",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "409",
      description = "VERIFICATION_STATUS_CONFLICT (a submission is already pending)",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public WorkerVerificationOverviewResponse submit(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestPart("data") WorkerApplicationRequest data,
      @RequestPart(name = "profilePhoto", required = false) MultipartFile profilePhoto,
      @RequestPart(name = "idCardFront", required = false) MultipartFile idCardFront,
      @RequestPart(name = "idCardBack", required = false) MultipartFile idCardBack,
      @RequestPart(name = "portrait", required = false) MultipartFile portrait,
      @RequestPart(name = "facePhoto", required = false) MultipartFile facePhoto,
      @RequestPart(name = "certificates", required = false) List<MultipartFile> certificates) {
    return verificationService.submit(
        principal.id(),
        data,
        new ApplicationFiles(
            profilePhoto, idCardFront, idCardBack, portrait, facePhoto, certificates));
  }

  @GetMapping("/documents/{documentId}")
  @Operation(summary = "Download one of the worker's own documents")
  @ApiResponse(responseCode = "200", description = "File content")
  @ApiResponse(
      responseCode = "404",
      description = "NOT_FOUND (also for documents of other workers)",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public ResponseEntity<byte[]> document(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long documentId) {
    return DocumentResponses.of(documentService.loadForOwner(documentId, principal.id()));
  }
}
