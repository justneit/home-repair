package com.homerepair.finance.payment;

import java.util.Map;

/** A verified payment result from VNPay (IPN or querydr). */
public record ProviderResult(
    boolean success,
    boolean cancelled,
    long amount,
    String providerTxnNo,
    String bankCode,
    String responseCode,
    String transactionStatus,
    String payDate) {

  public static ProviderResult fromIpn(Map<String, String> params, long amount) {
    String response = params.get("vnp_ResponseCode");
    String status = params.get("vnp_TransactionStatus");
    return new ProviderResult(
        "00".equals(response) && "00".equals(status),
        "24".equals(response),
        amount,
        params.get("vnp_TransactionNo"),
        params.get("vnp_BankCode"),
        response,
        status,
        params.get("vnp_PayDate"));
  }

  public String failureReason() {
    return success
        ? null
        : cancelled
            ? "Khách hàng hủy giao dịch"
            : "Giao dịch không thành công (mã " + responseCode + ")";
  }
}
