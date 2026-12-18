package com.homerepair.finance.payment;

import java.time.Instant;

/** One VNPay attempt (for an invoice or a wallet deposit). */
public record PaymentTxn(
    long id,
    String purpose,
    Long invoiceId,
    Long depositId,
    long payerId,
    String mode,
    String txnRef,
    long amount,
    String status,
    String paymentUrl,
    String createDate,
    String clientIp,
    Instant expiresAt,
    String providerTxnNo,
    String bankCode,
    String responseCode,
    String transactionStatus,
    String payDate,
    long excessAmount,
    String resultSource,
    String failureReason,
    Instant createdAt,
    Instant processedAt) {

  public boolean pending() {
    return "PENDING".equals(status);
  }

  public String orderInfo() {
    return "INVOICE".equals(purpose)
        ? "Thanh toan dich vu Homivo hoa don " + invoiceId
        : "Nap tien vi tho Homivo " + depositId;
  }
}
