package com.homerepair.quotation.controller;

import com.homerepair.common.response.ErrorResponse;
import com.homerepair.quotation.dto.AcceptQuotation;
import com.homerepair.quotation.dto.QuotationResponses.CustomerView;
import com.homerepair.quotation.enums.QuotationSort;
import com.homerepair.quotation.service.CustomerQuotationService;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customer/service-requests/{requestId}/quotations")
@SecurityRequirement(name = "bearerAuth")
@Tag(
    name = "Customer quotations",
    description =
        "Quotations received for the customer's own request. Prices are estimates; no payment or"
            + " deposit is required.")
public class CustomerQuotationController {

  private final CustomerQuotationService service;

  public CustomerQuotationController(CustomerQuotationService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(
      summary = "Received quotations (accepted first, then active, then closed)",
      description = "Withdrawn quotations are not listed.")
  public List<CustomerView> list(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long requestId,
      @RequestParam(defaultValue = "PRICE") QuotationSort sort) {
    return service.list(principal, requestId, sort);
  }

  @PostMapping("/{quotationId}/accept")
  @Operation(
      summary = "Accept a quotation and assign its worker",
      description =
          "Atomic: the request becomes ASSIGNED, the quotation ACCEPTED (frozen) and all other"
              + " active quotations CLOSED. No payment is taken.")
  @ApiResponse(
      responseCode = "409",
      description =
          "SERVICE_REQUEST_STATUS_CONFLICT (not open, e.g. already accepted),"
              + " QUOTATION_STATUS_CONFLICT, QUOTATION_CHANGED, QUOTATION_WORKER_INELIGIBLE",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public CustomerView accept(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long requestId,
      @PathVariable Long quotationId,
      @Valid @RequestBody AcceptQuotation body) {
    return service.accept(principal, requestId, quotationId, body.revision());
  }

  @PostMapping("/{quotationId}/reject")
  @Operation(summary = "Từ chối báo giá và đóng cuộc trò chuyện")
  public CustomerView reject(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable Long requestId,
      @PathVariable Long quotationId,
      @Valid @RequestBody AcceptQuotation body) {
    return service.reject(principal, requestId, quotationId, body.revision());
  }
}
