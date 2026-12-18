package com.homerepair.finance.payment;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.service.BookingPayments;
import com.homerepair.finance.payout.DepositService;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.vnpay.PaymentGateway;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Applies VNPay results. Only two sources can change a payment: a signed IPN (verified signature,
 * merchant code, reference and amount) and a signed querydr response requested by the server. The
 * browser return never changes state. Every result is applied at most once per attempt, and a
 * second successful payment of the same invoice becomes an excess refund instead of income.
 */
@Service
public class VnpayCallbacks {

  private static final Logger log = LoggerFactory.getLogger(VnpayCallbacks.class);

  /** How long after the link expiry the provider is still asked before giving up. */
  static final Duration EXPIRY_GRACE = Duration.ofMinutes(15);

  /** The JSON VNPay expects from the IPN endpoint. */
  public record IpnResponse(String RspCode, String Message) {}

  private final PaymentGateway gateway;
  private final PaymentTxnStore txns;
  private final InvoiceStore invoices;
  private final BookingPayments bookings;
  private final PaymentCompletion completion;
  private final DepositService deposits;
  private final FinanceNotifications notifications;
  private final Clock clock;

  public VnpayCallbacks(
      PaymentGateway gateway,
      PaymentTxnStore txns,
      InvoiceStore invoices,
      BookingPayments bookings,
      PaymentCompletion completion,
      DepositService deposits,
      FinanceNotifications notifications,
      Clock clock) {
    this.gateway = gateway;
    this.txns = txns;
    this.invoices = invoices;
    this.bookings = bookings;
    this.completion = completion;
    this.deposits = deposits;
    this.notifications = notifications;
    this.clock = clock;
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public IpnResponse ipn(Map<String, String> params) {
    Instant now = clock.instant();
    String ref = params.get("vnp_TxnRef");
    String payload = params.toString();
    if (!gateway.verify(params)) {
      txns.event(ref, "IPN", false, "INVALID_SIGNATURE", payload, now);
      return new IpnResponse("97", "Invalid signature");
    }
    if (!gateway.terminal().equals(params.get("vnp_TmnCode"))) {
      txns.event(ref, "IPN", true, "INVALID_MERCHANT", payload, now);
      return new IpnResponse("97", "Invalid merchant");
    }
    var found = ref == null ? java.util.Optional.<PaymentTxn>empty() : txns.byRef(ref);
    if (found.isEmpty()) {
      txns.event(ref, "IPN", true, "ORDER_NOT_FOUND", payload, now);
      return new IpnResponse("01", "Order not found");
    }
    PaymentTxn txn = found.get();
    Long amount = parseAmount(params.get("vnp_Amount"));
    if (amount == null || amount != txn.amount()) {
      txns.event(ref, "IPN", true, "AMOUNT_MISMATCH", payload, now);
      return new IpnResponse("04", "Invalid amount");
    }
    boolean applied = apply(txn, ProviderResult.fromIpn(params, amount), "IPN");
    txns.event(ref, "IPN", true, applied ? "APPLIED" : "ALREADY_CONFIRMED", payload, now);
    return applied
        ? new IpnResponse("00", "Confirm Success")
        : new IpnResponse("02", "Order already confirmed");
  }

  /**
   * Asks VNPay (querydr) for the result of a pending or expired attempt and applies it. Safe to
   * call repeatedly; returns the attempt afterwards.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public PaymentTxn reconcile(long txnId) {
    PaymentTxn txn = txns.get(txnId);
    if (!txn.pending() && !"EXPIRED".equals(txn.status())) {
      return txn;
    }
    Instant now = clock.instant();
    PaymentGateway.QueryResult result;
    try {
      result =
          gateway.query(
              new PaymentGateway.QueryRequest(
                  txn.txnRef(), txn.orderInfo(), txn.createDate(), "127.0.0.1"));
    } catch (RuntimeException ex) {
      log.warn("VNPay query for {} failed: {}", txn.txnRef(), ex.getMessage());
      txns.event(txn.txnRef(), "QUERY", false, "PROVIDER_UNAVAILABLE", ex.getMessage(), now);
      return txn;
    }
    if (!result.signatureValid()) {
      txns.event(txn.txnRef(), "QUERY", false, "INVALID_SIGNATURE", result.raw(), now);
      return txn;
    }
    txns.event(
        txn.txnRef(),
        "QUERY",
        true,
        "RC_" + result.responseCode() + "_TS_" + result.transactionStatus(),
        result.raw(),
        now);
    boolean expired = now.isAfter(txn.expiresAt().plus(EXPIRY_GRACE));
    if ("00".equals(result.responseCode())) {
      String status = result.transactionStatus();
      if ("00".equals(status)) {
        if (result.amount() == null || result.amount() != txn.amount()) {
          log.error("VNPay query amount mismatch for {}", txn.txnRef());
          notifications.admins(
              null,
              "mismatch:" + txn.txnRef(),
              "Giao dịch VNPay lệch số tiền cần đối soát",
              "/admin/finance/payments");
          return txn;
        }
        apply(txn, provider(result, true), "QUERY");
      } else if ("01".equals(status) || "05".equals(status)) {
        if (expired && txn.pending()) expire(txn);
      } else {
        apply(txn, provider(result, false), "QUERY");
      }
    } else if ("91".equals(result.responseCode()) && expired && txn.pending()) {
      expire(txn);
    } else {
      txns.checked(txn.id(), now.truncatedTo(ChronoUnit.MICROS));
    }
    return txns.get(txnId);
  }

  private static ProviderResult provider(PaymentGateway.QueryResult q, boolean success) {
    return new ProviderResult(
        success,
        false,
        q.amount() == null ? 0 : q.amount(),
        q.providerTxnNo(),
        q.bankCode(),
        q.responseCode(),
        q.transactionStatus(),
        q.payDate());
  }

  /** Applies a verified result once. Returns false when the attempt already had a final result. */
  boolean apply(PaymentTxn txn, ProviderResult result, String source) {
    if ("DEPOSIT".equals(txn.purpose())) {
      return deposits.apply(txn, result, source);
    }
    Invoice snapshot = invoices.get(txn.invoiceId());
    bookings.lock(snapshot.bookingId());
    Invoice invoice = invoices.lock(snapshot.id());
    PaymentTxn current = txns.lock(txn.id());
    if (!current.pending() && !"EXPIRED".equals(current.status())) {
      return false;
    }
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    if (result.success()) {
      boolean payable =
          (invoice.status().equals("PENDING_ONLINE") || invoice.status().equals("UNPAID"))
              && invoice.paidAmount() == 0
              && current.amount() == invoice.totalAmount();
      txns.result(
          current.id(),
          "SUCCEEDED",
          result.providerTxnNo(),
          result.bankCode(),
          result.responseCode(),
          result.transactionStatus(),
          result.payDate(),
          payable ? 0 : current.amount(),
          source,
          null,
          now);
      if (payable) {
        completion.finalize(invoice, "VNPAY", Actor.system(), now);
      } else {
        completion.excess(
            invoice,
            current,
            current.amount(),
            invoice.paid()
                ? "Thanh toán trùng cho hóa đơn đã thanh toán"
                : "Khoản thanh toán không khớp hóa đơn",
            now);
        resetIfNoPending(invoice, current.id(), now);
      }
    } else {
      txns.result(
          current.id(),
          result.cancelled() ? "CANCELLED" : "FAILED",
          result.providerTxnNo(),
          result.bankCode(),
          result.responseCode(),
          result.transactionStatus(),
          result.payDate(),
          0,
          source,
          result.failureReason(),
          now);
      resetIfNoPending(invoice, current.id(), now);
      notifications.user(
          invoice.customerId(),
          null,
          "payment:" + current.txnRef() + ":failed",
          "Thanh toán VNPay không thành công",
          "/customer/payments");
    }
    return true;
  }

  private void expire(PaymentTxn txn) {
    if ("DEPOSIT".equals(txn.purpose())) {
      deposits.expire(txn);
      return;
    }
    Invoice snapshot = invoices.get(txn.invoiceId());
    bookings.lock(snapshot.bookingId());
    Invoice invoice = invoices.lock(snapshot.id());
    PaymentTxn current = txns.lock(txn.id());
    if (!current.pending()) return;
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    txns.result(
        current.id(),
        "EXPIRED",
        null,
        null,
        null,
        null,
        null,
        0,
        "QUERY",
        "Hết hạn thanh toán",
        now);
    resetIfNoPending(invoice, current.id(), now);
  }

  private void resetIfNoPending(Invoice invoice, long except, Instant now) {
    if (!invoice.status().equals("PENDING_ONLINE")) return;
    boolean otherPending =
        txns.forInvoice(invoice.id()).stream().anyMatch(t -> t.id() != except && t.pending());
    if (!otherPending) invoices.status(invoice.id(), "UNPAID", null, now);
  }

  static Long parseAmount(String value) {
    if (value == null || !value.matches("\\d{1,15}")) return null;
    long raw = Long.parseLong(value);
    return raw % 100 == 0 ? raw / 100 : null;
  }
}
