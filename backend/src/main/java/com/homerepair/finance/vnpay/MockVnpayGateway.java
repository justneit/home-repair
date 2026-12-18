package com.homerepair.finance.vnpay;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Development-only stand-in for VNPay when no Sandbox credentials are configured. It signs and
 * verifies exactly like VNPay (same HMAC-SHA512 rules, with {@code app.vnpay.mock-secret}), so the
 * IPN, return and query handling run the same verified code paths. Payments are simulated from a
 * local page; refunds are reported as simulated, never as provider-confirmed.
 */
public class MockVnpayGateway implements PaymentGateway {

  /** What the simulated customer did on the mock payment page. */
  public enum Outcome {
    SUCCESS("00", "00"),
    FAILED("51", "02"),
    CANCELLED("24", "02");

    final String responseCode;
    final String transactionStatus;

    Outcome(String responseCode, String transactionStatus) {
      this.responseCode = responseCode;
      this.transactionStatus = transactionStatus;
    }
  }

  private record Result(long amount, Outcome outcome, String txnNo, String payDate) {}

  private final VnpayProperties properties;
  private final Clock clock;
  private final Map<String, Result> results = new ConcurrentHashMap<>();
  private final AtomicLong sequence = new AtomicLong(14_000_000);

  public MockVnpayGateway(VnpayProperties properties, Clock clock) {
    this.properties = properties;
    this.clock = clock;
  }

  @Override
  public String mode() {
    return "MOCK";
  }

  @Override
  public String terminal() {
    return properties.terminal();
  }

  @Override
  public String paymentUrl(PayRequest request) {
    String base = properties.returnUrl().replaceFirst("/payments/vnpay-return.*$", "");
    return base
        + "/payments/vnpay-mock?txnRef="
        + VnpaySigner.encode(request.txnRef())
        + "&amount="
        + request.amount();
  }

  @Override
  public boolean verify(Map<String, String> params) {
    return VnpaySigner.verify(properties.secret(), params);
  }

  /**
   * Simulates the customer finishing on the payment page and returns the signed parameters VNPay
   * would send to the IPN endpoint and the return URL.
   */
  public Map<String, String> complete(
      String txnRef, long amount, String orderInfo, Outcome outcome) {
    Result result =
        results.computeIfAbsent(
            txnRef,
            key ->
                new Result(
                    amount,
                    outcome,
                    String.valueOf(sequence.incrementAndGet()),
                    PaymentGateway.date(clock.instant())));
    Map<String, String> params = new LinkedHashMap<>();
    params.put("vnp_Amount", String.valueOf(result.amount() * 100));
    params.put("vnp_BankCode", "NCB");
    params.put("vnp_CardType", "ATM");
    params.put("vnp_OrderInfo", orderInfo);
    params.put("vnp_PayDate", result.payDate());
    params.put("vnp_ResponseCode", result.outcome().responseCode);
    params.put("vnp_TmnCode", properties.terminal());
    params.put("vnp_TransactionNo", result.txnNo());
    params.put("vnp_TransactionStatus", result.outcome().transactionStatus);
    params.put("vnp_TxnRef", txnRef);
    params.put("vnp_SecureHash", VnpaySigner.sign(properties.secret(), params));
    return params;
  }

  @Override
  public QueryResult query(QueryRequest request) {
    Result result = results.get(request.txnRef());
    if (result == null) {
      return new QueryResult(true, "91", null, null, null, null, null, "mock: not found");
    }
    return new QueryResult(
        true,
        "00",
        result.outcome().transactionStatus,
        result.amount(),
        result.txnNo(),
        "NCB",
        result.payDate(),
        "mock: " + result.outcome());
  }

  @Override
  public RefundResult refund(RefundRequest request) {
    return new RefundResult(
        true, "00", "05", "R" + sequence.incrementAndGet(), false, "mock: simulated refund");
  }

  /** Forgets simulated results (tests). */
  public void reset() {
    results.clear();
  }
}
