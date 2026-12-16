package com.homerepair.quotation.controller;

import com.homerepair.common.response.ErrorResponse;
import com.homerepair.common.response.PageResponse;
import com.homerepair.quotation.dto.QuotationForm;
import com.homerepair.quotation.dto.QuotationResponses.PricingPolicy;
import com.homerepair.quotation.dto.QuotationResponses.WorkerDetail;
import com.homerepair.quotation.dto.QuotationResponses.WorkerSummary;
import com.homerepair.quotation.dto.WithdrawQuotation;
import com.homerepair.quotation.enums.QuotationStatus;
import com.homerepair.quotation.service.WorkerQuotationService;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/worker/quotations")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Worker quotations", description = "Quotations of the signed-in approved worker")
public class WorkerQuotationController {

  private final WorkerQuotationService service;

  public WorkerQuotationController(WorkerQuotationService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(summary = "The worker's quotations, most recently changed first")
  public PageResponse<WorkerSummary> list(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam(required = false) QuotationStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int size) {
    return service.list(principal, status, page, size);
  }

  @GetMapping("/pricing")
  @Operation(summary = "Commission estimate settings (applied to labor only; not collected)")
  public PricingPolicy pricing() {
    return service.pricing();
  }

  @GetMapping("/{id}")
  @Operation(
      summary = "Quotation details with history",
      description = "customerContact is only present once the quotation was accepted.")
  public WorkerDetail get(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable Long id) {
    return service.get(principal, id);
  }

  @PutMapping("/{id}")
  @Operation(summary = "Edit a SUBMITTED quotation of an OPEN request (revision increases)")
  @ApiResponse(
      responseCode = "409",
      description = "QUOTATION_STATUS_CONFLICT or SERVICE_REQUEST_STATUS_CONFLICT",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public WorkerDetail update(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody QuotationForm form) {
    return service.update(principal, id, form);
  }

  @PostMapping("/{id}/withdraw")
  @Operation(summary = "Withdraw a SUBMITTED quotation (accepted ones cannot be withdrawn)")
  @ApiResponse(
      responseCode = "409",
      description = "QUOTATION_STATUS_CONFLICT",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public WorkerDetail withdraw(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long id,
      @Valid @RequestBody(required = false) WithdrawQuotation body) {
    return service.withdraw(principal, id, body == null ? null : body.reason());
  }
}
