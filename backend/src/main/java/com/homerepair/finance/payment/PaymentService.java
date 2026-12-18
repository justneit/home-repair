package com.homerepair.finance.payment;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.service.BookingPayments;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.payment.PaymentViews.Attempt;
import com.homerepair.finance.payment.PaymentViews.CashView;
import com.homerepair.finance.payment.PaymentViews.CustomerPayment;
import com.homerepair.finance.payment.PaymentViews.InvoiceView;
import com.homerepair.finance.payment.PaymentViews.Started;
import com.homerepair.finance.payment.PaymentViews.WorkerShare;
import com.homerepair.finance.policy.FinancePolicy;
import com.homerepair.finance.support.FinanceActors;
import com.homerepair.finance.support.FinanceActors.WorkerActor;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.vnpay.PaymentGateway;
import com.homerepair.finance.vnpay.VnpayProperties;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.entity.User;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer and worker payment actions on a booking's invoice: VNPay checkout, cash confirmation by
 * both parties, status checks and views. Every change locks request, booking, invoice (in that
 * order) so concurrent actions and provider callbacks are serialized.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class PaymentService {

  /** Who acts on a booking's payment. */
  public enum Side {
    CUSTOMER,
    WORKER
  }

  private record Owned(long bookingId, long requestId, String title, long partyUserId) {}

  private final JdbcClient db;
  private final FinanceActors actors;
  private final InvoiceStore invoices;
  private final PaymentTxnStore txns;
  private final PaymentReads reads;
  private final BookingPayments bookings;
  private final FinanceBookingListener listener;
  private final PaymentCompletion completion;
  private final VnpayCallbacks callbacks;
  private final PaymentGateway gateway;
  private final VnpayProperties vnpay;
  private final FinanceNotifications notifications;
  private final DisputeService disputes;
  private final RefundService refunds;
  private final Clock clock;

  public PaymentService(
      JdbcClient db,
      FinanceActors actors,
      InvoiceStore invoices,
      PaymentTxnStore txns,
      PaymentReads reads,
      BookingPayments bookings,
      FinanceBookingListener listener,
      PaymentCompletion completion,
      VnpayCallbacks callbacks,
      PaymentGateway gateway,
      VnpayProperties vnpay,
      FinanceNotifications notifications,
      DisputeService disputes,
      RefundService refunds,
      Clock clock) {
    this.db = db;
    this.actors = actors;
    this.invoices = invoices;
    this.txns = txns;
    this.reads = reads;
    this.bookings = bookings;
    this.listener = listener;
    this.completion = completion;
    this.callbacks = callbacks;
    this.gateway = gateway;
    this.vnpay = vnpay;
    this.notifications = notifications;
    this.disputes = disputes;
    this.refunds = refunds;
    this.clock = clock;
  }

  // --- views -----------------------------------------------------------------------------------

  /** The invoice of an own booking (404 if there is none yet). */
  public InvoiceView customerInvoice(AuthenticatedUser principal, long bookingId) {
    User customer = actors.customer(principal);
    Owned owned = ownedByCustomer(bookingId, customer.getId());
    return view(ensureInvoice(owned.bookingId()), owned, Side.CUSTOMER, customer.getId());
  }

  public InvoiceView workerInvoice(AuthenticatedUser principal, long bookingId) {
    WorkerActor worker = actors.worker(principal);
    Owned owned = ownedByWorker(bookingId, worker.profileId());
    return view(ensureInvoice(owned.bookingId()), owned, Side.WORKER, worker.userId());
  }

  @Transactional(readOnly = true)
  public List<CustomerPayment> customerPayments(AuthenticatedUser principal) {
    User customer = actors.customer(principal);
    return db.sql(
            """
            SELECT i.*, b.service_request_id, r.title FROM booking_invoices i
            JOIN bookings b ON b.id = i.booking_id
            JOIN service_requests r ON r.id = b.service_request_id
            WHERE i.customer_id = ? ORDER BY i.id DESC LIMIT 100
            """)
        .param(customer.getId())
        .query((rs, row) ->
            new CustomerPayment(
                rs.getLong("id"),
                rs.getLong("booking_id"),
                rs.getLong("service_request_id"),
                rs.getString("title"),
                rs.getString("status"),
                rs.getString("payment_method"),
                rs.getLong("total_amount"),
                rs.getLong("paid_amount"),
                rs.getLong("refunded_amount"),
                rs.getString("receipt_number"),
                DatabaseUtc.read(rs, "issued_at"),
                DatabaseUtc.read(rs, "paid_at")))
        .list();
  }

  // --- disputes and cash refunds ----------------------------------------------------------------

  /** A party disputes the invoice of an own booking (after payment: customer only). */
  public InvoiceView dispute(
      AuthenticatedUser principal, long bookingId, Side side, String reason) {
    long viewer;
    Owned owned;
    User user;
    if (side == Side.CUSTOMER) {
      user = actors.customer(principal);
      owned = ownedByCustomer(bookingId, user.getId());
    } else {
      WorkerActor worker = actors.worker(principal);
      user = worker.user();
      owned = ownedByWorker(bookingId, worker.profileId());
    }
    viewer = user.getId();
    disputes.open(owned.bookingId(), user, side.name(), reason);
    return view(invoices.findByBooking(owned.bookingId()).orElseThrow(), owned, side, viewer);
  }

  /** A party confirms that a cash refund was handed over (worker) or received (customer). */
  public InvoiceView confirmCashRefund(
      AuthenticatedUser principal, long bookingId, long refundId, Side side) {
    Owned owned;
    long viewer;
    if (side == Side.CUSTOMER) {
      User customer = actors.customer(principal);
      owned = ownedByCustomer(bookingId, customer.getId());
      viewer = customer.getId();
    } else {
      WorkerActor worker = actors.worker(principal);
      owned = ownedByWorker(bookingId, worker.profileId());
      viewer = worker.userId();
    }
    Invoice invoice =
        invoices
            .findByBooking(owned.bookingId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    if (refunds.invoiceOf(refundId) != invoice.id()) throw new ApiException(ErrorCode.NOT_FOUND);
    refunds.confirmCash(refundId, side == Side.CUSTOMER, viewer);
    return view(invoices.get(invoice.id()), owned, side, viewer);
  }

  // --- VNPay -----------------------------------------------------------------------------------

  /**
   * Starts (or resumes) a VNPay checkout for the full invoice amount. Not possible while another
   * online attempt is unresolved, after a cash confirmation, during a dispute or once paid.
   */
  public Started payOnline(AuthenticatedUser principal, long bookingId, String clientIp) {
    User customer = actors.customer(principal);
    Owned owned = ownedByCustomer(bookingId, customer.getId());
    ensureInvoice(owned.bookingId());
    bookings.lock(owned.bookingId());
    Invoice invoice = invoices.lockByBooking(owned.bookingId()).orElseThrow();
    Instant now = now();
    switch (invoice.status()) {
      case "PENDING_ONLINE" -> {
        var live =
            txns.forInvoice(invoice.id()).stream()
                .filter(PaymentTxn::pending)
                .filter(t -> t.expiresAt().isAfter(now))
                .findFirst();
        if (live.isPresent()) {
          var t = live.get();
          return new Started(t.txnRef(), t.paymentUrl(), t.mode(), t.expiresAt());
        }
        throw new ApiException(ErrorCode.PAYMENT_ONLINE_PENDING);
      }
      case "PENDING_CASH" -> {
        var cash = lockActiveCash(invoice.id());
        if (cash.customerConfirmedAt() != null || cash.workerConfirmedAt() != null) {
          throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
        }
        setCashStatus(cash.id(), "CANCELLED", null, null, now);
      }
      case "UNPAID" -> {}
      default -> throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    }
    if (invoice.totalAmount() <= 0) {
      throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    }
    String ref = PaymentTxnStore.newReference("HVP");
    Instant expires = now.plus(vnpay.expiry());
    String createDate = PaymentGateway.date(now);
    long id =
        txns.insert(
            "INVOICE",
            invoice.id(),
            null,
            customer.getId(),
            gateway.mode(),
            ref,
            invoice.totalAmount(),
            createDate,
            clientIp,
            expires,
            now);
    PaymentTxn txn = txns.get(id);
    String url =
        gateway.paymentUrl(
            new PaymentGateway.PayRequest(
                ref,
                invoice.totalAmount(),
                txn.orderInfo(),
                createDate,
                PaymentGateway.date(expires),
                clientIp));
    txns.setUrl(id, url);
    invoices.status(invoice.id(), "PENDING_ONLINE", "VNPAY", now);
    return new Started(ref, url, gateway.mode(), expires);
  }

  /** Asks VNPay for the result of the invoice's unresolved attempts (server-to-server query). */
  @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NEVER)
  public InvoiceView checkOnline(AuthenticatedUser principal, long bookingId) {
    User customer = actors.customer(principal);
    Owned owned = ownedByCustomer(bookingId, customer.getId());
    Invoice invoice =
        invoices
            .findByBooking(owned.bookingId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    for (var txn : txns.forInvoice(invoice.id())) {
      if (txn.pending() || "EXPIRED".equals(txn.status())) {
        callbacks.reconcile(txn.id());
      }
    }
    return view(invoices.get(invoice.id()), owned, Side.CUSTOMER, customer.getId());
  }

  // --- cash ------------------------------------------------------------------------------------

  /**
   * One party confirms the cash amount (customer: paid; worker: received). The payment is finalized
   * only when both confirmed the full amount; any discrepancy waits for an administrator.
   * Confirmations cannot be changed afterwards.
   */
  public InvoiceView confirmCash(
      AuthenticatedUser principal, long bookingId, Side side, long amount) {
    if (amount <= 0 || amount > 1_000_000_000L) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("amount", "Nhập số tiền mặt đã giao nhận."));
    }
    Owned owned;
    User user;
    Actor actor;
    if (side == Side.CUSTOMER) {
      user = actors.customer(principal);
      owned = ownedByCustomer(bookingId, user.getId());
      actor = Actor.customer(user);
    } else {
      var worker = actors.worker(principal);
      user = worker.user();
      owned = ownedByWorker(bookingId, worker.profileId());
      actor = Actor.worker(user);
    }
    ensureInvoice(owned.bookingId());
    bookings.lock(owned.bookingId());
    Invoice invoice = invoices.lockByBooking(owned.bookingId()).orElseThrow();
    Instant now = now();
    switch (invoice.status()) {
      case "UNPAID" -> {
        startCash(invoice, now);
        invoice = invoices.lock(invoice.id());
      }
      case "PENDING_CASH" -> {}
      case "PENDING_ONLINE" -> throw new ApiException(ErrorCode.PAYMENT_ONLINE_PENDING);
      case "PAID" -> {
        // A late confirmation after the payment was finalized changes nothing.
        if ("CASH".equals(invoice.paymentMethod())) {
          return view(invoice, owned, side, user.getId());
        }
        throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
      }
      default -> throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    }
    CashView cash = lockActiveCash(invoice.id());
    boolean customerSide = side == Side.CUSTOMER;
    Long mine = customerSide ? cash.customerAmount() : cash.workerAmount();
    if (mine != null) {
      if (mine == amount) return view(invoice, owned, side, user.getId());
      throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    }
    db.sql(
            customerSide
                ? "UPDATE cash_payments SET customer_amount = ?, customer_confirmed_at = ? WHERE id = ?"
                : "UPDATE cash_payments SET worker_amount = ?, worker_confirmed_at = ? WHERE id = ?")
        .params(amount, DatabaseUtc.write(now), cash.id())
        .update();
    Long other = customerSide ? cash.workerAmount() : cash.customerAmount();
    if (other == null) {
      String title =
          customerSide
              ? "Khách hàng xác nhận đã trả tiền mặt – vui lòng xác nhận đã nhận"
              : "Thợ xác nhận đã nhận tiền mặt – vui lòng xác nhận đã trả";
      if (customerSide) {
        notifications.wallet(
            invoice.walletId(),
            user.getId(),
            "cash:" + cash.id() + ":customer",
            title,
            "/worker/bookings/" + owned.bookingId());
      } else {
        notifications.user(
            invoice.customerId(),
            user.getId(),
            "cash:" + cash.id() + ":worker",
            title,
            "/customer/requests/" + owned.requestId());
      }
    } else if (other == amount && amount >= invoice.totalAmount()) {
      setCashStatus(cash.id(), "CONFIRMED", null, null, now);
      completion.finalize(invoice, "CASH", actor, now);
      if (amount > invoice.totalAmount()) {
        openCashExcess(invoice, amount - invoice.totalAmount(), now);
      }
    } else {
      setCashStatus(cash.id(), "MISMATCH", null, null, now);
      notifications.admins(
          user.getId(),
          "cash:" + cash.id() + ":mismatch",
          "Xác nhận tiền mặt không khớp cần xử lý",
          "/admin/finance/payments/" + invoice.id());
    }
    return view(invoices.get(invoice.id()), owned, side, user.getId());
  }

  /** The customer withdraws the cash choice before anyone confirmed. */
  public InvoiceView cancelCash(AuthenticatedUser principal, long bookingId) {
    User customer = actors.customer(principal);
    Owned owned = ownedByCustomer(bookingId, customer.getId());
    bookings.lock(owned.bookingId());
    Invoice invoice =
        invoices
            .lockByBooking(owned.bookingId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    if (!invoice.status().equals("PENDING_CASH")) {
      throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    }
    CashView cash = lockActiveCash(invoice.id());
    if (cash.customerConfirmedAt() != null || cash.workerConfirmedAt() != null) {
      throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    }
    Instant now = now();
    setCashStatus(cash.id(), "CANCELLED", null, null, now);
    invoices.status(invoice.id(), "UNPAID", null, now);
    return view(invoices.get(invoice.id()), owned, Side.CUSTOMER, customer.getId());
  }

  /** The customer chooses cash without confirming yet (lets the worker confirm first). */
  public InvoiceView chooseCash(AuthenticatedUser principal, long bookingId) {
    User customer = actors.customer(principal);
    Owned owned = ownedByCustomer(bookingId, customer.getId());
    ensureInvoice(owned.bookingId());
    bookings.lock(owned.bookingId());
    Invoice invoice = invoices.lockByBooking(owned.bookingId()).orElseThrow();
    switch (invoice.status()) {
      case "UNPAID" -> startCash(invoice, now());
      case "PENDING_CASH" -> {}
      case "PENDING_ONLINE" -> throw new ApiException(ErrorCode.PAYMENT_ONLINE_PENDING);
      default -> throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    }
    return view(invoices.get(invoice.id()), owned, Side.CUSTOMER, customer.getId());
  }

  private void startCash(Invoice invoice, Instant now) {
    db.sql(
            """
            INSERT INTO cash_payments (invoice_id, amount, status, started_at)
            VALUES (?,?,'AWAITING',?)
            """)
        .params(invoice.id(), invoice.totalAmount(), DatabaseUtc.write(now))
        .update();
    invoices.status(invoice.id(), "PENDING_CASH", "CASH", now);
  }

  /** Excess cash: the worker returns it directly; both parties (or an admin) confirm. */
  private void openCashExcess(Invoice invoice, long excess, Instant now) {
    db.sql(
            """
            INSERT INTO refunds
              (invoice_id, kind, method, amount, commissionable_amount, material_amount, status,
               reason, created_at, updated_at)
            VALUES (?,'EXCESS_PAYMENT','CASH',?,0,0,'AWAITING_CONFIRMATION',?,?,?)
            """)
        .params(
            invoice.id(),
            excess,
            "Tiền mặt trả thừa so với hóa đơn",
            DatabaseUtc.write(now),
            DatabaseUtc.write(now))
        .update();
  }

  CashView lockActiveCash(long invoiceId) {
    return db.sql(
            """
            SELECT * FROM cash_payments WHERE invoice_id = ? AND status IN ('AWAITING','MISMATCH')
            FOR UPDATE
            """)
        .param(invoiceId)
        .query(PaymentReads::cash)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT));
  }

  void setCashStatus(long id, String status, Long resolvedBy, String note, Instant now) {
    db.sql(
            """
            UPDATE cash_payments SET status = ?, resolved_by_id = COALESCE(?, resolved_by_id),
              resolution_note = COALESCE(?, resolution_note),
              resolved_at = CASE WHEN ? IS NULL THEN resolved_at ELSE ? END
            WHERE id = ?
            """)
        .params(status, resolvedBy, note, resolvedBy, DatabaseUtc.write(now), id)
        .update();
  }

  // --- helpers ---------------------------------------------------------------------------------

  /**
   * The booking's invoice. Bookings that were already waiting for payment before the finance module
   * existed get their invoice here, from the final amounts fixed at confirmation.
   */
  Invoice ensureInvoice(long bookingId) {
    return invoices
        .findByBooking(bookingId)
        .orElseGet(() -> {
          var booking = bookings.lock(bookingId);
          listener.sync(booking, now());
          return invoices
              .findByBooking(bookingId)
              .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
        });
  }

  private Owned ownedByCustomer(long bookingId, long customerId) {
    return db.sql(
            """
            SELECT b.id, b.service_request_id, r.title, p.user_id FROM bookings b
            JOIN service_requests r ON r.id = b.service_request_id
            JOIN worker_profiles p ON p.id = b.worker_profile_id
            WHERE b.id = ? AND b.customer_id = ?
            """)
        .params(bookingId, customerId)
        .query((rs, row) -> new Owned(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getLong(4)))
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private Owned ownedByWorker(long bookingId, long profileId) {
    return db.sql(
            """
            SELECT b.id, b.service_request_id, r.title, b.customer_id FROM bookings b
            JOIN service_requests r ON r.id = b.service_request_id
            WHERE b.id = ? AND b.worker_profile_id = ?
            """)
        .params(bookingId, profileId)
        .query((rs, row) -> new Owned(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getLong(4)))
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  InvoiceView view(Invoice invoice, Owned owned, Side side, long viewerId) {
    Instant now = clock.instant();
    var cash = reads.latestCash(invoice.id()).orElse(null);
    var activeCash =
        cash != null && (cash.status().equals("AWAITING") || cash.status().equals("MISMATCH"))
            ? cash
            : null;
    var refunds = reads.refunds(invoice.id());
    var dispute = reads.latestDispute(invoice.id()).orElse(null);
    boolean openDispute = dispute != null && dispute.status().equals("OPEN");
    List<Attempt> attempts =
        txns.forInvoice(invoice.id()).stream()
            .map(t ->
                new Attempt(
                    t.txnRef(),
                    t.amount(),
                    t.status(),
                    t.mode(),
                    t.createdAt(),
                    t.expiresAt(),
                    t.processedAt(),
                    t.failureReason(),
                    side == Side.CUSTOMER
                            && t.pending()
                            && t.payerId() == viewerId
                            && t.expiresAt().isAfter(now)
                        ? t.paymentUrl()
                        : null))
            .toList();
    List<String> actions = new ArrayList<>();
    String status = invoice.status();
    boolean noCashConfirmations =
        activeCash == null
            || (activeCash.customerConfirmedAt() == null && activeCash.workerConfirmedAt() == null);
    if (side == Side.CUSTOMER) {
      if (status.equals("UNPAID") || (status.equals("PENDING_CASH") && noCashConfirmations)) {
        actions.add("PAY_ONLINE");
      }
      if (status.equals("PENDING_ONLINE")) {
        actions.add("CHECK_ONLINE");
        if (attempts.stream().anyMatch(a -> a.paymentUrl() != null)) actions.add("RESUME_ONLINE");
      }
      if (status.equals("UNPAID")) actions.add("CHOOSE_CASH");
      if (status.equals("UNPAID")
          || (status.equals("PENDING_CASH")
              && activeCash != null
              && activeCash.customerConfirmedAt() == null)) {
        actions.add("CONFIRM_CASH");
      }
      if (status.equals("PENDING_CASH") && noCashConfirmations) actions.add("CANCEL_CASH");
      if (!openDispute
          && (status.equals("UNPAID")
              || status.equals("PENDING_CASH")
              || (status.equals("PAID") && invoice.refundedAmount() < invoice.paidAmount()))) {
        actions.add("OPEN_DISPUTE");
      }
    } else {
      if (status.equals("UNPAID")
          || (status.equals("PENDING_CASH")
              && activeCash != null
              && activeCash.workerConfirmedAt() == null)) {
        actions.add("CONFIRM_CASH");
      }
      if (!openDispute && (status.equals("UNPAID") || status.equals("PENDING_CASH"))) {
        actions.add("OPEN_DISPUTE");
      }
    }
    boolean awaitingMine =
        refunds.stream()
            .anyMatch(r ->
                r.status().equals("AWAITING_CONFIRMATION")
                    && (side == Side.CUSTOMER
                        ? r.customerConfirmedAt() == null
                        : r.workerConfirmedAt() == null));
    if (awaitingMine) actions.add("CONFIRM_REFUND");
    WorkerShare share = null;
    if (side == Side.WORKER) {
      var earning =
          db.sql("SELECT status, settle_after FROM worker_earnings WHERE invoice_id = ?")
              .param(invoice.id())
              .query(
                  (rs, row) -> new Object[] {rs.getString(1), DatabaseUtc.read(rs, "settle_after")})
              .optional();
      share =
          new WorkerShare(
              BigDecimal.valueOf(invoice.commissionRateBps()).movePointLeft(4),
              invoice.commissionableAmount(),
              invoice.commissionAmount(),
              invoice.workerShare(),
              invoice.commissionReversed(),
              earning.map(e -> (String) e[0]).orElse(null),
              earning.map(e -> (Instant) e[1]).orElse(null));
    }
    return new InvoiceView(
        invoice.id(),
        invoice.bookingId(),
        owned.requestId(),
        owned.title(),
        status,
        invoice.paymentMethod(),
        invoice.laborAmount(),
        invoice.materialAmount(),
        invoice.inspectionFeeAmount(),
        invoice.discountAmount(),
        invoice.totalAmount(),
        invoice.paidAmount(),
        invoice.refundedAmount(),
        invoice.receiptNumber(),
        invoice.issuedAt(),
        invoice.paidAt(),
        share,
        attempts,
        cash,
        refunds,
        dispute,
        actions,
        gateway.mode());
  }

  /** Helper for admin views. */
  public static BigDecimal rate(FinancePolicy policy) {
    return policy.commissionRate();
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
