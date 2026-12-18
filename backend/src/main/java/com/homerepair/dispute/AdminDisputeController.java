package com.homerepair.dispute;

import com.homerepair.admin.support.AdminAccess;
import com.homerepair.finance.payment.PaymentViews.RefundView;
import com.homerepair.finance.payment.RefundService;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Dispute case management for administrators. */
@RestController
@RequestMapping("/api/v1/admin/disputes")
public class AdminDisputeController {

  private final AdminDisputeService service;
  private final AdminAccess access;
  private final RefundService refunds;

  public AdminDisputeController(
      AdminDisputeService service, AdminAccess access, RefundService refunds) {
    this.service = service;
    this.access = access;
    this.refunds = refunds;
  }

  @GetMapping
  public AdminDisputeService.CaseList list(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String openedBy,
      @RequestParam(required = false) Long bookingId,
      @RequestParam(defaultValue = "false") boolean mine,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    var admin = access.require(p);
    return service.list(
        admin.getId(),
        blank(q),
        blank(status),
        blank(category),
        blank(openedBy),
        bookingId,
        mine,
        from,
        to,
        page,
        size);
  }

  @GetMapping("/{id}")
  public AdminDisputeService.CaseDetail get(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long id) {
    access.require(p);
    return service.detail(id);
  }

  @GetMapping("/{id}/attachments/{attachmentId}")
  @Operation(summary = "An evidence image (access is audited)")
  public ResponseEntity<byte[]> attachment(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @PathVariable long attachmentId) {
    var admin = access.require(p);
    return ParticipantDisputeController.image(service.file(admin.getId(), id, attachmentId));
  }

  @PostMapping("/{id}/review")
  @Operation(summary = "Start the investigation and take the case")
  public AdminDisputeService.CaseDetail review(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody(required = false) AdminDisputeService.Review body) {
    return service.review(access.require(p), id, body);
  }

  @PostMapping("/{id}/evidence-requests")
  public AdminDisputeService.CaseDetail requestEvidence(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody AdminDisputeService.EvidenceRequest body) {
    return service.requestEvidence(access.require(p), id, body);
  }

  @PostMapping("/{id}/notes")
  public AdminDisputeService.CaseDetail note(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody AdminDisputeService.Note body) {
    return service.note(access.require(p), id, body);
  }

  @PostMapping("/{id}/resolution")
  @Operation(summary = "Resolve the case; an online refund is sent to the gateway after commit")
  public AdminDisputeService.CaseDetail resolve(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody AdminDisputeService.Resolution body) {
    var admin = access.require(p);
    var resolved = service.resolve(admin, id, body);
    if (resolved.refundToExecute() != null) {
      RefundView view = refunds.view(resolved.refundToExecute());
      if ("VNPAY".equals(view.method()) && "PENDING".equals(view.status())) {
        refunds.execute(view.id(), admin.getId());
      }
    }
    return service.detail(id);
  }

  @PostMapping("/{id}/close")
  public AdminDisputeService.CaseDetail close(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody AdminDisputeService.Closure body) {
    return service.close(access.require(p), id, body);
  }

  private static String blank(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
