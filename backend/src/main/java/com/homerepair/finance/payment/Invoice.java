package com.homerepair.finance.payment;

import java.time.Instant;

/** The final approved invoice of a booking (immutable amounts except through resolutions). */
public record Invoice(
    long id,
    long bookingId,
    long customerId,
    long walletId,
    long policyId,
    long laborAmount,
    long materialAmount,
    long inspectionFeeAmount,
    long discountAmount,
    long commissionableAmount,
    int commissionRateBps,
    long commissionAmount,
    long totalAmount,
    String status,
    String paymentMethod,
    long paidAmount,
    long refundedAmount,
    long refundedCommissionable,
    long commissionReversed,
    String receiptNumber,
    Instant issuedAt,
    Instant paidAt) {

  public boolean paid() {
    return "PAID".equals(status);
  }

  public long workerShare() {
    return totalAmount - commissionAmount;
  }
}
