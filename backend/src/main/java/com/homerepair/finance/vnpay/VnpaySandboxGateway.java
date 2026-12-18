package com.homerepair.finance.vnpay;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** The official VNPay Sandbox (payment page, querydr and refund merchant API, version 2.1.0). */
public class VnpaySandboxGateway implements PaymentGateway {

  private static final Logger log = LoggerFactory.getLogger(VnpaySandboxGateway.class);
  static final String VERSION = "2.1.0";

  private final VnpayProperties properties;
  private final RestClient http;
  private final Clock clock;

  public VnpaySandboxGateway(VnpayProperties properties, Clock clock) {
    this.properties = properties;
    this.clock = clock;
    var factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(properties.timeout());
    factory.setReadTimeout(properties.timeout());
    this.http = RestClient.builder().requestFactory(factory).build();
  }

  @Override
  public String mode() {
    return "SANDBOX";
  }

  @Override
  public String terminal() {
    return properties.terminal();
  }

  @Override
  public String paymentUrl(PayRequest request) {
    Map<String, String> params = new LinkedHashMap<>();
    params.put("vnp_Version", VERSION);
    params.put("vnp_Command", "pay");
    params.put("vnp_TmnCode", properties.terminal());
    params.put("vnp_Amount", String.valueOf(request.amount() * 100));
    params.put("vnp_CreateDate", request.createDate());
    params.put("vnp_CurrCode", "VND");
    params.put("vnp_IpAddr", request.clientIp());
    params.put("vnp_Locale", "vn");
    params.put("vnp_OrderInfo", request.orderInfo());
    params.put("vnp_OrderType", "other");
    params.put("vnp_ReturnUrl", properties.returnUrl());
    params.put("vnp_ExpireDate", request.expireDate());
    params.put("vnp_TxnRef", request.txnRef());
    String query = VnpaySigner.canonical(params);
    return properties.payUrl()
        + "?"
        + query
        + "&vnp_SecureHash="
        + VnpaySigner.hmacSha512(properties.secret(), query);
  }

  @Override
  public boolean verify(Map<String, String> params) {
    return VnpaySigner.verify(properties.secret(), params);
  }

  @Override
  public QueryResult query(QueryRequest request) {
    String requestId = requestId();
    String createDate = PaymentGateway.date(clock.instant());
    Map<String, String> body = new LinkedHashMap<>();
    body.put("vnp_RequestId", requestId);
    body.put("vnp_Version", VERSION);
    body.put("vnp_Command", "querydr");
    body.put("vnp_TmnCode", properties.terminal());
    body.put("vnp_TxnRef", request.txnRef());
    body.put("vnp_OrderInfo", request.orderInfo());
    body.put("vnp_TransactionDate", request.transactionDate());
    body.put("vnp_CreateDate", createDate);
    body.put("vnp_IpAddr", request.serverIp());
    body.put(
        "vnp_SecureHash",
        VnpaySigner.pipe(
            properties.secret(),
            requestId,
            VERSION,
            "querydr",
            properties.terminal(),
            request.txnRef(),
            request.transactionDate(),
            createDate,
            request.serverIp(),
            request.orderInfo()));
    Map<String, String> r = call(body);
    String expected =
        VnpaySigner.pipe(
            properties.secret(),
            r.get("vnp_ResponseId"),
            r.get("vnp_Command"),
            r.get("vnp_ResponseCode"),
            r.get("vnp_Message"),
            r.get("vnp_TmnCode"),
            r.get("vnp_TxnRef"),
            r.get("vnp_Amount"),
            r.get("vnp_BankCode"),
            r.get("vnp_PayDate"),
            r.get("vnp_TransactionNo"),
            r.get("vnp_TransactionType"),
            r.get("vnp_TransactionStatus"),
            r.get("vnp_OrderInfo"),
            r.get("vnp_PromotionCode"),
            r.get("vnp_PromotionAmount"));
    return new QueryResult(
        VnpaySigner.equalsHash(expected, r.get("vnp_SecureHash")),
        r.get("vnp_ResponseCode"),
        r.get("vnp_TransactionStatus"),
        amount(r.get("vnp_Amount")),
        r.get("vnp_TransactionNo"),
        r.get("vnp_BankCode"),
        r.get("vnp_PayDate"),
        r.toString());
  }

  @Override
  public RefundResult refund(RefundRequest request) {
    String requestId = requestId();
    String createDate = PaymentGateway.date(clock.instant());
    String type = request.full() ? "02" : "03";
    String amount = String.valueOf(request.amount() * 100);
    String txnNo = request.providerTxnNo() == null ? "" : request.providerTxnNo();
    Map<String, String> body = new LinkedHashMap<>();
    body.put("vnp_RequestId", requestId);
    body.put("vnp_Version", VERSION);
    body.put("vnp_Command", "refund");
    body.put("vnp_TmnCode", properties.terminal());
    body.put("vnp_TransactionType", type);
    body.put("vnp_TxnRef", request.txnRef());
    body.put("vnp_Amount", amount);
    body.put("vnp_OrderInfo", request.orderInfo());
    body.put("vnp_TransactionNo", txnNo);
    body.put("vnp_TransactionDate", request.transactionDate());
    body.put("vnp_CreateBy", request.createBy());
    body.put("vnp_CreateDate", createDate);
    body.put("vnp_IpAddr", request.serverIp());
    body.put(
        "vnp_SecureHash",
        VnpaySigner.pipe(
            properties.secret(),
            requestId,
            VERSION,
            "refund",
            properties.terminal(),
            type,
            request.txnRef(),
            amount,
            txnNo,
            request.transactionDate(),
            request.createBy(),
            createDate,
            request.serverIp(),
            request.orderInfo()));
    Map<String, String> r = call(body);
    String expected =
        VnpaySigner.pipe(
            properties.secret(),
            r.get("vnp_ResponseId"),
            r.get("vnp_Command"),
            r.get("vnp_ResponseCode"),
            r.get("vnp_Message"),
            r.get("vnp_TmnCode"),
            r.get("vnp_TxnRef"),
            r.get("vnp_Amount"),
            r.get("vnp_BankCode"),
            r.get("vnp_PayDate"),
            r.get("vnp_TransactionNo"),
            r.get("vnp_TransactionType"),
            r.get("vnp_TransactionStatus"),
            r.get("vnp_OrderInfo"));
    boolean valid = VnpaySigner.equalsHash(expected, r.get("vnp_SecureHash"));
    return new RefundResult(
        valid,
        r.get("vnp_ResponseCode"),
        r.get("vnp_TransactionStatus"),
        r.get("vnp_TransactionNo"),
        valid && "00".equals(r.get("vnp_ResponseCode")),
        r.toString());
  }

  @SuppressWarnings("unchecked")
  private Map<String, String> call(Map<String, String> body) {
    try {
      Map<String, Object> response =
          http.post()
              .uri(properties.apiUrl())
              .contentType(MediaType.APPLICATION_JSON)
              .body(body)
              .retrieve()
              .body(Map.class);
      Map<String, String> result = new LinkedHashMap<>();
      if (response != null) {
        response.forEach((k, v) -> result.put(k, v == null ? null : String.valueOf(v)));
      }
      return result;
    } catch (RestClientException ex) {
      log.warn("VNPay merchant API call failed: {}", ex.getMessage());
      throw new ApiException(ErrorCode.PAYMENT_PROVIDER_UNAVAILABLE);
    }
  }

  private static String requestId() {
    return UUID.randomUUID().toString().replace("-", "");
  }

  static Long amount(String value) {
    if (value == null || value.isBlank()) return null;
    try {
      return Long.parseLong(value) / 100;
    } catch (NumberFormatException ex) {
      return null;
    }
  }
}
