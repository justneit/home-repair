package com.homerepair.finance.payment;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.finance.vnpay.MockVnpayGateway;
import com.homerepair.finance.vnpay.PaymentGateway;
import com.homerepair.security.AuthenticatedUser;
import java.time.Clock;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The browser comes back from VNPay to the frontend return page, which forwards the query string
 * here. The redirect never changes a payment by itself: its signature is checked for display, and
 * the result is taken from a verified IPN or from a server-side query (querydr) to VNPay.
 */
@Service
public class PaymentReturnService {

  /** What the return page shows. */
  public record ReturnStatus(
      String txnRef,
      String purpose,
      Long bookingId,
      Long depositId,
      long amount,
      String status,
      boolean signatureValid,
      String responseCode,
      String mode) {}

  private final PaymentTxnStore txns;
  private final VnpayCallbacks callbacks;
  private final InvoiceStore invoices;
  private final PaymentGateway gateway;
  private final Clock clock;

  public PaymentReturnService(
      PaymentTxnStore txns,
      VnpayCallbacks callbacks,
      InvoiceStore invoices,
      PaymentGateway gateway,
      Clock clock) {
    this.txns = txns;
    this.callbacks = callbacks;
    this.invoices = invoices;
    this.gateway = gateway;
    this.clock = clock;
  }

  @Transactional(propagation = Propagation.NEVER)
  public ReturnStatus handle(AuthenticatedUser principal, Map<String, String> params) {
    String ref = params.get("vnp_TxnRef");
    PaymentTxn txn = owned(principal, ref);
    boolean valid = gateway.verify(params);
    txns.event(
        ref,
        "RETURN",
        valid,
        valid ? "RECEIVED" : "INVALID_SIGNATURE",
        params.toString(),
        clock.instant());
    if (txn.pending()) {
      // Ask the provider directly; the redirect parameters are never trusted on their own.
      txn = callbacks.reconcile(txn.id());
    }
    return status(txn, valid, valid ? params.get("vnp_ResponseCode") : null);
  }

  /** Current state of an own attempt (polling while the IPN is on its way). */
  @Transactional(propagation = Propagation.NEVER)
  public ReturnStatus status(AuthenticatedUser principal, String txnRef) {
    PaymentTxn txn = owned(principal, txnRef);
    if (txn.pending()) txn = callbacks.reconcile(txn.id());
    return status(txn, true, txn.responseCode());
  }

  /**
   * Mock provider only: the payer finishes the simulated checkout. The signed parameters are
   * delivered to the IPN handler exactly as VNPay would (unless {@code deliverIpn} is false, which
   * simulates a lost IPN), and returned so the page can redirect to the return URL.
   */
  @Transactional(propagation = Propagation.NEVER)
  public Map<String, String> completeMock(
      AuthenticatedUser principal,
      String txnRef,
      MockVnpayGateway.Outcome outcome,
      boolean deliverIpn) {
    if (!(gateway instanceof MockVnpayGateway mock)) {
      throw new ApiException(ErrorCode.NOT_FOUND);
    }
    PaymentTxn txn = owned(principal, txnRef);
    var params = mock.complete(txn.txnRef(), txn.amount(), txn.orderInfo(), outcome);
    if (deliverIpn) callbacks.ipn(params);
    return params;
  }

  private PaymentTxn owned(AuthenticatedUser principal, String txnRef) {
    if (txnRef == null || txnRef.isBlank()) throw new ApiException(ErrorCode.NOT_FOUND);
    return txns.byRef(txnRef)
        .filter(t -> t.payerId() == principal.id())
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private ReturnStatus status(PaymentTxn txn, boolean valid, String responseCode) {
    Long bookingId = txn.invoiceId() == null ? null : invoices.get(txn.invoiceId()).bookingId();
    return new ReturnStatus(
        txn.txnRef(),
        txn.purpose(),
        bookingId,
        txn.depositId(),
        txn.amount(),
        txn.status(),
        valid,
        responseCode,
        txn.mode());
  }
}
