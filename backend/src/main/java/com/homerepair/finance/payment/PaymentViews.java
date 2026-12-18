package com.homerepair.finance.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** API shapes of invoices and payments. Customers never see commission fields. */
public final class PaymentViews {

  private PaymentViews() {}

  public record InvoiceView(
      long id,
      long bookingId,
      long requestId,
      String requestTitle,
      String status,
      String paymentMethod,
      long laborAmount,
      long materialAmount,
      long inspectionFeeAmount,
      long discountAmount,
      long totalAmount,
      long paidAmount,
      long refundedAmount,
      String receiptNumber,
      Instant issuedAt,
      Instant paidAt,
      WorkerShare earnings,
      List<Attempt> attempts,
      CashView cash,
      List<RefundView> refunds,
      DisputeView dispute,
      List<String> actions,
      String providerMode) {}

  public record WorkerShare(
      BigDecimal commissionRate,
      long commissionableAmount,
      long commissionAmount,
      long workerShare,
      long commissionReversed,
      String earningStatus,
      Instant settleAfter) {}

  public record Attempt(
      String txnRef,
      long amount,
      String status,
      String mode,
      Instant createdAt,
      Instant expiresAt,
      Instant processedAt,
      String failureReason,
      String paymentUrl) {}

  public record CashView(
      long id,
      String status,
      long amount,
      Long customerAmount,
      Instant customerConfirmedAt,
      Long workerAmount,
      Instant workerConfirmedAt,
      Instant startedAt,
      Instant escalatedAt,
      String resolutionNote) {}

  public record RefundView(
      long id,
      long invoiceId,
      String kind,
      String method,
      long amount,
      long commissionableAmount,
      long materialAmount,
      long commissionReversed,
      String status,
      boolean providerConfirmed,
      String reason,
      Instant createdAt,
      Instant completedAt,
      Instant workerConfirmedAt,
      Instant customerConfirmedAt) {}

  public record DisputeView(
      long id,
      long invoiceId,
      long bookingId,
      String stage,
      String status,
      String openedByRole,
      String reason,
      long heldAmount,
      String outcome,
      String resolutionNote,
      Instant createdAt,
      Instant resolvedAt) {}

  public record Started(String txnRef, String paymentUrl, String mode, Instant expiresAt) {}

  /** A row of the customer's payment history. */
  public record CustomerPayment(
      long invoiceId,
      long bookingId,
      long requestId,
      String requestTitle,
      String status,
      String paymentMethod,
      long totalAmount,
      long paidAmount,
      long refundedAmount,
      String receiptNumber,
      Instant issuedAt,
      Instant paidAt) {}
}
