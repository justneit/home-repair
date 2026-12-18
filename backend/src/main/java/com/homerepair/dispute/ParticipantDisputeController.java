package com.homerepair.dispute;

import com.homerepair.common.response.PageResponse;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import org.springframework.http.CacheControl;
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

/**
 * Dispute cases for customers and workers. The same endpoints are exposed under the customer and
 * the worker prefix; the service checks the caller's role and participation on every request.
 */
@RestController
@RequestMapping({"/api/v1/customer/disputes", "/api/v1/worker/disputes"})
public class ParticipantDisputeController {

  private final DisputeCaseService service;

  public ParticipantDisputeController(DisputeCaseService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(summary = "The caller's dispute cases")
  public PageResponse<DisputeCaseService.Summary> mine(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.mine(p, status == null || status.isBlank() ? null : status, page, size);
  }

  @GetMapping("/eligibility")
  @Operation(summary = "Whether the caller can open a case for a booking, and which categories")
  public DisputeCaseService.Eligibility eligibility(
      @AuthenticationPrincipal AuthenticatedUser p, @RequestParam long bookingId) {
    return service.eligibility(p, bookingId);
  }

  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(summary = "Open a dispute case with a statement and optional evidence images")
  public DisputeCaseService.ParticipantView open(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestPart("case") DisputeCaseService.Submission submission,
      @RequestPart(required = false) List<MultipartFile> files) {
    return service.open(p, submission, files == null ? List.of() : files);
  }

  @GetMapping("/{id}")
  public DisputeCaseService.ParticipantView get(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long id) {
    return service.get(p, id);
  }

  @PostMapping(value = "/{id}/statements", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @Operation(summary = "Add a statement and evidence (answers an evidence request)")
  public DisputeCaseService.ParticipantView statement(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestPart("statement") DisputeCaseService.Statement statement,
      @RequestPart(required = false) List<MultipartFile> files) {
    return service.addStatement(p, id, statement, files == null ? List.of() : files);
  }

  @PostMapping("/{id}/withdraw")
  @Operation(summary = "Withdraw a case the caller opened")
  public DisputeCaseService.ParticipantView withdraw(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody DisputeCaseService.Withdrawal body) {
    return service.withdraw(p, id, body);
  }

  @GetMapping("/{id}/attachments/{attachmentId}")
  public ResponseEntity<byte[]> attachment(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @PathVariable long attachmentId) {
    return image(service.file(p, id, attachmentId));
  }

  static ResponseEntity<byte[]> image(DisputeStore.FileData file) {
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(file.contentType()))
        .contentLength(file.content().length)
        .cacheControl(CacheControl.noStore().cachePrivate())
        .header("X-Content-Type-Options", "nosniff")
        .header("Content-Security-Policy", "default-src 'none'; sandbox")
        .body(file.content());
  }
}
