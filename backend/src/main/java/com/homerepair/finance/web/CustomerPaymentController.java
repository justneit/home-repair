package com.homerepair.finance.web;

import com.homerepair.finance.payment.PaymentService;
import com.homerepair.finance.payment.PaymentService.Side;
import com.homerepair.finance.payment.PaymentViews.CustomerPayment;
import com.homerepair.finance.payment.PaymentViews.InvoiceView;
import com.homerepair.finance.payment.PaymentViews.Started;
import com.homerepair.finance.web.WorkerFinanceController.Amount;
import com.homerepair.finance.web.WorkerFinanceController.Reason;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customer")
@SecurityRequirement(name = "bearerAuth")
@Tag(
    name = "Customer payments",
    description =
        "Pays the final invoice after the service result was confirmed: VNPay (Sandbox) or cash"
            + " confirmed by both parties. A payment is never marked successful from the browser"
            + " redirect alone.")
public class CustomerPaymentController {

  private final PaymentService payments;

  public CustomerPaymentController(PaymentService payments) {
    this.payments = payments;
  }

  @GetMapping("/payments")
  @Operation(summary = "Invoices and receipts of the customer, newest first")
  public List<CustomerPayment> list(@AuthenticationPrincipal AuthenticatedUser principal) {
    return payments.customerPayments(principal);
  }

  @GetMapping("/bookings/{id}/invoice")
  @Operation(summary = "Invoice of an own booking with payment attempts, cash state and refunds")
  public InvoiceView invoice(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable long id) {
    return payments.customerInvoice(principal, id);
  }

  @PostMapping("/bookings/{id}/payments/vnpay")
  @Operation(summary = "Start or resume a VNPay checkout for the full invoice amount")
  public Started payOnline(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable long id,
      HttpServletRequest request) {
    return payments.payOnline(principal, id, WorkerFinanceController.clientIp(request));
  }

  @PostMapping("/bookings/{id}/payments/check")
  @Operation(summary = "Ask VNPay (server-side) for the result of the pending online attempt")
  public InvoiceView check(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable long id) {
    return payments.checkOnline(principal, id);
  }

  @PostMapping("/bookings/{id}/payments/cash")
  @Operation(summary = "Choose to pay the worker in cash")
  public InvoiceView chooseCash(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable long id) {
    return payments.chooseCash(principal, id);
  }

  @PostMapping("/bookings/{id}/payments/cash/confirm")
  @Operation(summary = "Confirm the cash amount handed to the worker")
  public InvoiceView confirmCash(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable long id,
      @RequestBody Amount body) {
    return payments.confirmCash(
        principal, id, Side.CUSTOMER, body.amount() == null ? -1 : body.amount());
  }

  @PostMapping("/bookings/{id}/payments/cash/cancel")
  @Operation(summary = "Switch back from cash before any confirmation")
  public InvoiceView cancelCash(
      @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable long id) {
    return payments.cancelCash(principal, id);
  }

  @PostMapping("/bookings/{id}/payments/dispute")
  @Operation(summary = "Refuse or dispute the invoice; only the affected funds are held")
  public InvoiceView dispute(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable long id,
      @RequestBody Reason body) {
    return payments.dispute(principal, id, Side.CUSTOMER, body.reason());
  }

  @PostMapping("/bookings/{id}/refunds/{refundId}/confirm")
  @Operation(summary = "Confirm a cash refund was received")
  public InvoiceView confirmRefund(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @PathVariable long id,
      @PathVariable long refundId) {
    return payments.confirmCashRefund(principal, id, refundId, Side.CUSTOMER);
  }
}
