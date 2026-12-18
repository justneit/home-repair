package com.homerepair.finance.payment;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.service.BookingPayments;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.ledger.Ledger;
import com.homerepair.finance.ledger.LedgerAccount;
import com.homerepair.finance.payment.PaymentViews.DisputeView;
import com.homerepair.finance.support.FinanceAudit;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.wallet.WalletStore;
import com.homerepair.user.entity.User;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Payment disputes. Before payment (e.g. the customer refuses to pay) the invoice is frozen until
 * an administrator decides what is payable. After payment only the affected worker funds are held:
 * the invoice's pending earnings stop settling, and already settled earnings are moved to the
 * locked balance as far as they are still available. The booking's chat evidence is retained while
 * the dispute is open (see the chat retention hold).
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class DisputeService {

  /** Administrator decision. */
  public enum Outcome {
    /** Before payment: the invoice stands as issued. */
    PAYABLE,
    /** Before payment: a different final amount (partial completion, agreed reduction). */
    ADJUSTED,
    /** Before payment: nothing is payable; no payment transaction is created. */
    WAIVED,
    /** After payment: held funds are released to the worker. */
    RELEASED,
    /** After payment: held funds are released, then a refund is created. */
    REFUNDED
  }

  public record Resolution(
      Outcome outcome,
      Long laborCost,
      Long materialCost,
      Boolean inspectionOnly,
      Long refundCommissionable,
      Long refundMaterial,
      String note) {}

  private final JdbcClient db;
  private final InvoiceStore invoices;
  private final BookingPayments bookings;
  private final WalletStore wallets;
  private final Ledger ledger;
  private final RefundService refunds;
  private final FinanceAudit audit;
  private final FinanceNotifications notifications;
  private final Clock clock;
  private final ApplicationEventPublisher events;

  public DisputeService(
      JdbcClient db,
      InvoiceStore invoices,
      BookingPayments bookings,
      WalletStore wallets,
      Ledger ledger,
      RefundService refunds,
      FinanceAudit audit,
      FinanceNotifications notifications,
      Clock clock,
      ApplicationEventPublisher events) {
    this.events = events;
    this.db = db;
    this.invoices = invoices;
    this.bookings = bookings;
    this.wallets = wallets;
    this.ledger = ledger;
    this.refunds = refunds;
    this.audit = audit;
    this.notifications = notifications;
    this.clock = clock;
  }

  /** Opens a dispute on a booking's invoice (ownership already checked by the caller). */
  public DisputeView open(long bookingId, User user, String role, String reason) {
    return open(bookingId, user, role, reason, true);
  }

  /**
   * Opens a payment dispute. {@code notify} is false when the caller (a dispute case) sends its own
   * notifications, so participants and administrators are not alerted twice.
   */
  public DisputeView open(long bookingId, User user, String role, String reason, boolean notify) {
    if (reason == null || reason.strip().length() < 10 || reason.strip().length() > 500) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("reason", "Mô tả vấn đề (10–500 ký tự)."));
    }
    bookings.lock(bookingId);
    Invoice invoice =
        invoices.lockByBooking(bookingId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    boolean open =
        db.sql("SELECT COUNT(*) FROM payment_disputes WHERE invoice_id = ? AND status = 'OPEN'")
                .param(invoice.id())
                .query(Long.class)
                .single()
            > 0;
    if (open) throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    String stage;
    long held = 0;
    Instant now = now();
    switch (invoice.status()) {
      case "UNPAID", "PENDING_CASH" -> stage = "BEFORE_PAYMENT";
      case "PAID" -> {
        if (!role.equals("CUSTOMER") || invoice.refundedAmount() >= invoice.paidAmount()) {
          throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
        }
        stage = "AFTER_PAYMENT";
      }
      case "PENDING_ONLINE" -> throw new ApiException(ErrorCode.PAYMENT_ONLINE_PENDING);
      default -> throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    }
    var key = new GeneratedKeyHolder();
    db.sql(
            """
            INSERT INTO payment_disputes
              (invoice_id, booking_id, stage, opened_by_id, opened_by_role, reason, status, created_at)
            VALUES (?,?,?,?,?,?,'OPEN',?)
            """)
        .params(
            invoice.id(),
            bookingId,
            stage,
            user.getId(),
            role,
            reason.strip(),
            DatabaseUtc.write(now))
        .update(key);
    long id = key.getKey().longValue();
    if (stage.equals("BEFORE_PAYMENT")) {
      invoices.status(invoice.id(), "DISPUTED", invoice.paymentMethod(), now);
    } else {
      held = hold(invoice, id, now);
    }
    audit.record(user.getId(), role, "DISPUTE_OPENED", "DISPUTE", id, reason, "stage=" + stage);
    events.publishEvent(
        new PaymentDisputeEvents.Opened(id, bookingId, user.getId(), role, stage, reason.strip()));
    if (!notify) return get(id);
    notifications.admins(
        user.getId(),
        "payment-dispute:" + id,
        "Có tranh chấp thanh toán cần xử lý",
        "/admin/finance/disputes");
    if (role.equals("CUSTOMER")) {
      notifications.wallet(
          invoice.walletId(),
          user.getId(),
          "payment-dispute:" + id,
          "Khách hàng mở tranh chấp thanh toán",
          "/worker/bookings/" + bookingId);
    } else {
      notifications.user(
          invoice.customerId(),
          user.getId(),
          "payment-dispute:" + id,
          "Thợ mở tranh chấp thanh toán",
          "/customer/payments");
    }
    return get(id);
  }

  /**
   * Resolves an open dispute. Returns the id of a refund to execute after commit (REFUNDED on an
   * online payment), or {@code null}.
   */
  public Long resolve(long adminId, User admin, long disputeId, Resolution resolution) {
    if (resolution.note() == null || resolution.note().strip().length() < 10) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("note", "Nhập kết quả xử lý (ít nhất 10 ký tự)."));
    }
    DisputeView snapshot = get(disputeId);
    bookings.lock(snapshot.bookingId());
    Invoice invoice = invoices.lock(snapshot.invoiceId());
    DisputeView dispute =
        db.sql("SELECT * FROM payment_disputes WHERE id = ? FOR UPDATE")
            .param(disputeId)
            .query(PaymentReads::dispute)
            .single();
    if (!dispute.status().equals("OPEN")) throw new ApiException(ErrorCode.FINANCE_STATUS_CONFLICT);
    boolean before = dispute.stage().equals("BEFORE_PAYMENT");
    Outcome outcome = resolution.outcome();
    if (outcome == null
        || before
            != (outcome == Outcome.PAYABLE
                || outcome == Outcome.ADJUSTED
                || outcome == Outcome.WAIVED)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("outcome", "Kết quả không phù hợp với tranh chấp."));
    }
    Instant now = now();
    String note = resolution.note().strip();
    Long refundId = null;
    // Close first: the dispute no longer blocks settlement or payment once decided.
    db.sql(
            """
            UPDATE payment_disputes SET status = 'RESOLVED', outcome = ?, resolution_note = ?,
              resolved_by_id = ?, resolved_at = ? WHERE id = ?
            """)
        .params(outcome.name(), note, adminId, DatabaseUtc.write(now), disputeId)
        .update();
    switch (outcome) {
      case PAYABLE -> reopenInvoice(invoice, now);
      case ADJUSTED -> {
        long labor = require(resolution.laborCost(), "laborCost");
        long material =
            Boolean.TRUE.equals(resolution.inspectionOnly())
                ? 0
                : require(resolution.materialCost(), "materialCost");
        if (labor + material <= 0) {
          throw new ApiException(
              ErrorCode.VALIDATION_ERROR,
              Map.of("laborCost", "Dùng 'Miễn thanh toán' cho số tiền 0."));
        }
        cancelCash(invoice.id(), adminId, note, now);
        bookings.reviseSettlement(
            invoice.bookingId(),
            labor,
            material,
            Boolean.TRUE.equals(resolution.inspectionOnly()),
            note,
            Actor.admin(admin));
        invoices.status(invoice.id(), "UNPAID", null, now);
      }
      case WAIVED -> {
        cancelCash(invoice.id(), adminId, note, now);
        // The booking listener marks the invoice WAIVED and releases the reservation.
        bookings.reviseSettlement(invoice.bookingId(), 0, 0, false, note, Actor.admin(admin));
      }
      case RELEASED -> release(invoice, dispute, now);
      case REFUNDED -> {
        release(invoice, dispute, now);
        refundId =
            refunds.create(
                invoice.id(),
                new RefundService.Request(
                    require(resolution.refundCommissionable(), "refundCommissionable"),
                    require(resolution.refundMaterial(), "refundMaterial"),
                    note),
                disputeId,
                adminId);
      }
    }
    audit.admin(adminId, "DISPUTE_RESOLVED", "DISPUTE", disputeId, note, "outcome=" + outcome);
    events.publishEvent(
        new PaymentDisputeEvents.Resolved(
            disputeId, invoice.bookingId(), adminId, outcome.name(), note));
    String title = "Tranh chấp thanh toán đã được giải quyết";
    notifications.user(
        invoice.customerId(),
        adminId,
        "payment-dispute:" + disputeId + ":resolved",
        title,
        "/customer/payments");
    notifications.wallet(
        invoice.walletId(),
        adminId,
        "payment-dispute:" + disputeId + ":resolved",
        title,
        "/worker/bookings/" + invoice.bookingId());
    boolean online = refundId != null && "VNPAY".equals(invoice.paymentMethod());
    return online ? refundId : null;
  }

  private void reopenInvoice(Invoice invoice, Instant now) {
    boolean activeCash =
        db.sql(
                    "SELECT COUNT(*) FROM cash_payments WHERE invoice_id = ? AND status IN ('AWAITING','MISMATCH')")
                .param(invoice.id())
                .query(Long.class)
                .single()
            > 0;
    invoices.status(
        invoice.id(), activeCash ? "PENDING_CASH" : "UNPAID", activeCash ? "CASH" : null, now);
  }

  private void cancelCash(long invoiceId, long adminId, String note, Instant now) {
    db.sql(
            """
            UPDATE cash_payments SET status = 'CANCELLED', resolved_by_id = ?, resolution_note = ?,
              resolved_at = ? WHERE invoice_id = ? AND status IN ('AWAITING','MISMATCH')
            """)
        .params(adminId, note, DatabaseUtc.write(now), invoiceId)
        .update();
  }

  /** Holds the worker's funds of a paid invoice. Returns the amount moved to the locked balance. */
  private long hold(Invoice invoice, long disputeId, Instant now) {
    var wallet = wallets.lock(invoice.walletId());
    var earning =
        db.sql(
                "SELECT id, status, remaining_amount FROM worker_earnings WHERE invoice_id = ? FOR UPDATE")
            .param(invoice.id())
            .query((rs, n) -> new Object[] {rs.getLong(1), rs.getString(2), rs.getLong(3)})
            .optional();
    if (earning.isEmpty()) return 0; // cash payment: nothing of this invoice is in the wallet
    var e = earning.get();
    if ("PENDING".equals(e[1])) {
      db.sql("UPDATE worker_earnings SET status = 'HELD', hold_reason = ? WHERE id = ?")
          .params("Tranh chấp #" + disputeId, e[0])
          .update();
      return 0;
    }
    if (!"SETTLED".equals(e[1])) return 0;
    long held = Math.min(wallet.available(), (long) e[2]);
    if (held > 0) {
      ledger.post(
          new Ledger.Entry(
                  "DISPUTE_HOLD", "dispute-hold:" + disputeId, "Tạm giữ tiền do tranh chấp")
              .wallet(wallet.id())
              .invoice(invoice.id())
              .booking(invoice.bookingId())
              .reference("DISPUTE", disputeId)
              .post(LedgerAccount.WORKER_AVAILABLE, -held)
              .post(LedgerAccount.WORKER_LOCKED, held));
      db.sql("UPDATE payment_disputes SET held_amount = ? WHERE id = ?")
          .params(held, disputeId)
          .update();
    }
    return held;
  }

  private void release(Invoice invoice, DisputeView dispute, Instant now) {
    wallets.lock(invoice.walletId());
    db.sql(
            """
            UPDATE worker_earnings SET status = 'PENDING', hold_reason = NULL
            WHERE invoice_id = ? AND status = 'HELD'
            """)
        .param(invoice.id())
        .update();
    if (dispute.heldAmount() > 0) {
      ledger.post(
          new Ledger.Entry(
                  "DISPUTE_RELEASE", "dispute-release:" + dispute.id(), "Giải phóng tiền tạm giữ")
              .wallet(invoice.walletId())
              .invoice(invoice.id())
              .booking(invoice.bookingId())
              .reference("DISPUTE", dispute.id())
              .post(LedgerAccount.WORKER_LOCKED, -dispute.heldAmount())
              .post(LedgerAccount.WORKER_AVAILABLE, dispute.heldAmount()));
    }
  }

  @Transactional(readOnly = true)
  public List<DisputeView> list(String status) {
    return db.sql(
            "SELECT * FROM payment_disputes WHERE (? IS NULL OR status = ?) ORDER BY id DESC LIMIT 200")
        .params(status, status)
        .query(PaymentReads::dispute)
        .list();
  }

  public DisputeView get(long id) {
    return db.sql("SELECT * FROM payment_disputes WHERE id = ?")
        .param(id)
        .query(PaymentReads::dispute)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private static long require(Long value, String field) {
    if (value == null || value < 0) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of(field, "Bắt buộc, không âm."));
    }
    return value;
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
