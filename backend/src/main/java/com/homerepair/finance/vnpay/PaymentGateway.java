package com.homerepair.finance.vnpay;

import java.time.Instant;
import java.util.Map;

/** The VNPay API as used by Homivo: payment links, transaction queries and refunds. */
public interface PaymentGateway {

  /** {@code SANDBOX} (official VNPay Sandbox) or {@code MOCK} (local development provider). */
  String mode();

  /** A signed payment URL. */
  String paymentUrl(PayRequest request);

  /** Server-to-server status query (querydr). The response signature is verified. */
  QueryResult query(QueryRequest request);

  /** Server-to-server refund. The response signature is verified. */
  RefundResult refund(RefundRequest request);

  /** Verifies the signature of IPN/return parameters. */
  boolean verify(Map<String, String> params);

  /** The merchant terminal code requests must carry. */
  String terminal();

  record PayRequest(
      String txnRef,
      long amount,
      String orderInfo,
      String createDate,
      String expireDate,
      String clientIp) {}

  record QueryRequest(String txnRef, String orderInfo, String transactionDate, String serverIp) {}

  /**
   * @param responseCode API result ("00" = the query succeeded, "91" = transaction not found)
   * @param transactionStatus payment result ("00" = paid, "01" = not completed, "02" = failed)
   */
  record QueryResult(
      boolean signatureValid,
      String responseCode,
      String transactionStatus,
      Long amount,
      String providerTxnNo,
      String bankCode,
      String payDate,
      String raw) {}

  record RefundRequest(
      String txnRef,
      long amount,
      boolean full,
      String providerTxnNo,
      String transactionDate,
      String createBy,
      String orderInfo,
      String serverIp) {}

  /**
   * @param providerConfirmed true only when the official provider confirmed the refund; the mock
   *     provider returns simulated refunds.
   */
  record RefundResult(
      boolean signatureValid,
      String responseCode,
      String transactionStatus,
      String providerTxnNo,
      boolean providerConfirmed,
      String raw) {}

  /** VNPay date format (GMT+7). */
  static String date(Instant instant) {
    return java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
        .withZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
        .format(instant);
  }
}
