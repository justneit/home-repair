package com.homerepair.finance.payment;

import com.homerepair.booking.service.BookingPayments;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.ledger.Ledger;
import com.homerepair.finance.ledger.LedgerAccount;
import com.homerepair.finance.payment.PaymentViews.RefundView;
import com.homerepair.finance.policy.FinancePolicyService;
import com.homerepair.finance.support.FinanceAudit;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.vnpay.PaymentGateway;
import com.homerepair.finance.wallet.DebtBook;
import com.homerepair.finance.wallet.WalletStore;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Customer refunds (full or partial) and refunds of excess/duplicate payments.
 *
 * <ul>
 *   <li>Commission is reversed in proportion to the refunded commissionable amount (labor and
 *       inspection fee); refunding materials never reverses labor commission. Cumulative rounding
 *       keeps several partial refunds consistent.
 *   <li>VNPay refunds go through the provider's refund API; the mock provider's refunds are marked
 *       simulated (not provider-confirmed). An uncertain provider answer leaves the refund
 *       PROCESSING for reconciliation instead of retrying blindly.
 *   <li>The worker's share comes from the invoice's pending earnings, then the available balance;
 *       anything already withdrawn becomes a refund shortfall debt (never a negative balance).
 *   <li>Cash refunds are made by the worker directly; both parties confirm, or an admin resolves.
 * </ul>
 */
@Service
public class RefundService {

  private static final Logger log = LoggerFactory.getLogger(RefundService.class);

  /** A refund request split into its commissionable and material parts. */
  public record Request(long commissionableAmount, long materialAmount, String reason) {
    public long amount() {
      return commissionableAmount + materialAmount;
    }
  }

  private record Row(
      long id,
      long invoiceId,
      Long txnId,
      String kind,
      String method,
      long amount,
      long commissionable,
      long material,
      String status,
      Instant workerConfirmedAt,
      Instant customerConfirmedAt) {}

  private final JdbcClient db;
  private final InvoiceStore invoices;
  private final PaymentTxnStore txns;
  private final BookingPayments bookings;
  private final WalletStore wallets;
  private final DebtBook debts;
  private final Ledger ledger;
  private final FinancePolicyService policies;
  private final PaymentGateway gateway;
  private final FinanceAudit audit;
  private final FinanceNotifications notifications;
  private final TransactionTemplate tx;
  private final Clock clock;

  public RefundService(
      JdbcClient db,
      InvoiceStore invoices,
      PaymentTxnStore txns,
      BookingPayments bookings,
      WalletStore wallets,
      DebtBook debts,
      Ledger ledger,
      FinancePolicyService policies,
      PaymentGateway gateway,
      FinanceAudit audit,
      FinanceNotifications notifications,
      PlatformTransactionManager transactions,
      Clock clock) {
    this.db = db;
    this.invoices = invoices;
    this.txns = txns;
    this.bookings = bookings;
    this.wallets = wallets;
    this.debts = debts;
    this.ledger = ledger;
    this.policies = policies;
    this.gateway = gateway;
    this.audit = audit;
    this.notifications = notifications;
    this.tx = new TransactionTemplate(transactions);
    this.clock = clock;
  }

  /**
   * Creates a customer refund on a paid invoice (inside the caller's transaction). Online refunds
   * must then be executed with {@link #execute}; cash refunds wait for confirmations.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public long create(long invoiceId, Request request, Long disputeId, long adminId) {
    if (request.reason() == null
        || request.reason().strip().length() < 10
        || request.reason().strip().length() > 500) {
      throw invalid("reason", "Nhập lý do hoàn tiền (10–500 ký tự).");
    }
    if (request.commissionableAmount() < 0
        || request.materialAmount() < 0
        || request.amount() <= 0) {
      throw invalid("amount", "Số tiền hoàn phải lớn hơn 0.");
    }
    Invoice snapshot = invoices.get(invoiceId);
    bookings.lock(snapshot.bookingId());
    Invoice invoice = invoices.lock(invoiceId);
    if (!invoice.paid()) throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    var open =
        db.sql(
                """
                SELECT COALESCE(SUM(commissionable_amount),0), COALESCE(SUM(material_amount),0)
                FROM refunds WHERE invoice_id = ? AND kind = 'CUSTOMER_REFUND'
                  AND status IN ('PENDING','PROCESSING','AWAITING_CONFIRMATION')
                """)
            .param(invoiceId)
            .query((rs, row) -> new long[] {rs.getLong(1), rs.getLong(2)})
            .single();
    long refundedMaterial = invoice.refundedAmount() - invoice.refundedCommissionable();
    long maxCommissionable =
        invoice.commissionableAmount() - invoice.refundedCommissionable() - open[0];
    long maxMaterial = invoice.materialAmount() - refundedMaterial - open[1];
    if (request.commissionableAmount() > maxCommissionable) {
      throw invalid(
          "commissionableAmount", "Tối đa " + PaymentCompletion.vnd(maxCommissionable) + " ₫.");
    }
    if (request.materialAmount() > maxMaterial) {
      throw invalid("materialAmount", "Tối đa " + PaymentCompletion.vnd(maxMaterial) + " ₫.");
    }
    Long txnId = null;
    if ("VNPAY".equals(invoice.paymentMethod())) {
      txnId =
          txns.forInvoice(invoiceId).stream()
              .filter(t -> t.status().equals("SUCCEEDED") && t.excessAmount() == 0)
              .map(PaymentTxn::id)
              .findFirst()
              .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT));
    }
    Instant now = now();
    var key = new GeneratedKeyHolder();
    db.sql(
            """
            INSERT INTO refunds
              (invoice_id, payment_transaction_id, dispute_id, kind, method, amount,
               commissionable_amount, material_amount, status, reason, created_by_id, created_at,
               updated_at)
            VALUES (?,?,?,'CUSTOMER_REFUND',?,?,?,?,?,?,?,?,?)
            """)
        .params(
            invoiceId,
            txnId,
            disputeId,
            invoice.paymentMethod(),
            request.amount(),
            request.commissionableAmount(),
            request.materialAmount(),
            "CASH".equals(invoice.paymentMethod()) ? "AWAITING_CONFIRMATION" : "PENDING",
            request.reason().strip(),
            adminId,
            DatabaseUtc.write(now),
            DatabaseUtc.write(now))
        .update(key);
    long id = key.getKey().longValue();
    audit.admin(
        adminId,
        "REFUND_CREATED",
        "REFUND",
        id,
        request.reason(),
        "invoice=%d, amount=%d, commissionable=%d, material=%d, method=%s"
            .formatted(
                invoiceId,
                request.amount(),
                request.commissionableAmount(),
                request.materialAmount(),
                invoice.paymentMethod()));
    String title =
        "CASH".equals(invoice.paymentMethod())
            ? "Hoàn tiền mặt %s ₫ cần được xác nhận"
                .formatted(PaymentCompletion.vnd(request.amount()))
            : "Yêu cầu hoàn %s ₫ đang được xử lý"
                .formatted(PaymentCompletion.vnd(request.amount()));
    notifications.user(
        invoice.customerId(), adminId, "refund:" + id + ":created", title, "/customer/payments");
    notifications.wallet(
        invoice.walletId(),
        adminId,
        "refund:" + id + ":created",
        title,
        "/worker/bookings/" + invoice.bookingId());
    return id;
  }

  /**
   * Sends a pending (or failed, or uncertain) online refund to the provider and applies the result.
   * The provider is called outside any database transaction.
   */
  public RefundView execute(long refundId, long adminId) {
    Row prepared =
        tx.execute(status -> {
          Row row = lock(refundId);
          if (!row.method().equals("VNPAY")
              || !(row.status().equals("PENDING")
                  || row.status().equals("FAILED")
                  || row.status().equals("PROCESSING"))) {
            throw new ApiException(ErrorCode.FINANCE_STATUS_CONFLICT);
          }
          setStatus(refundId, "PROCESSING", null, null, now());
          return row;
        });
    PaymentTxn original = txns.get(prepared.txnId());
    PaymentGateway.RefundResult result;
    try {
      result =
          gateway.refund(
              new PaymentGateway.RefundRequest(
                  original.txnRef(),
                  prepared.amount(),
                  prepared.amount() == original.amount(),
                  original.providerTxnNo(),
                  original.createDate(),
                  "admin-" + adminId,
                  "Hoan tien hoa don " + prepared.invoiceId(),
                  "127.0.0.1"));
    } catch (RuntimeException ex) {
      log.warn("VNPay refund {} uncertain: {}", refundId, ex.getMessage());
      txns.event(
          original.txnRef(), "REFUND", false, "PROVIDER_UNAVAILABLE", ex.getMessage(), now());
      return view(refundId);
    }
    txns.event(
        original.txnRef(),
        "REFUND",
        result.signatureValid(),
        "RC_" + result.responseCode(),
        result.raw(),
        now());
    if (!result.signatureValid() || "94".equals(result.responseCode())) {
      return view(refundId); // stays PROCESSING: reconcile later, never retry blindly
    }
    tx.executeWithoutResult(status -> {
      if ("00".equals(result.responseCode())) {
        complete(
            refundId, result.providerConfirmed(), result.responseCode(), result.providerTxnNo());
      } else {
        setStatus(refundId, "FAILED", result.responseCode(), null, now());
        audit.admin(
            adminId, "REFUND_FAILED", "REFUND", refundId, null, "code=" + result.responseCode());
      }
    });
    return view(refundId);
  }

  /** A party confirms a cash refund; both confirmations complete it. */
  @Transactional
  public void confirmCash(long refundId, boolean customer, long userId) {
    Row snapshot = row(refundId);
    Invoice invoice = invoices.get(snapshot.invoiceId());
    bookings.lock(invoice.bookingId());
    invoices.lock(invoice.id());
    Row row = lock(refundId);
    if (!row.status().equals("AWAITING_CONFIRMATION")) {
      throw new ApiException(ErrorCode.FINANCE_STATUS_CONFLICT);
    }
    Instant now = now();
    db.sql(
            customer
                ? "UPDATE refunds SET customer_confirmed_at = COALESCE(customer_confirmed_at, ?), updated_at = ? WHERE id = ?"
                : "UPDATE refunds SET worker_confirmed_at = COALESCE(worker_confirmed_at, ?), updated_at = ? WHERE id = ?")
        .params(DatabaseUtc.write(now), DatabaseUtc.write(now), refundId)
        .update();
    Row after = row(refundId);
    if (after.workerConfirmedAt() != null && after.customerConfirmedAt() != null) {
      complete(refundId, false, null, null);
    } else if (customer) {
      notifications.wallet(
          invoice.walletId(),
          userId,
          "refund:" + refundId + ":customer",
          "Khách hàng xác nhận đã nhận tiền hoàn – vui lòng xác nhận",
          "/worker/bookings/" + invoice.bookingId());
    } else {
      notifications.user(
          invoice.customerId(),
          userId,
          "refund:" + refundId + ":worker",
          "Thợ xác nhận đã hoàn tiền mặt – vui lòng xác nhận",
          "/customer/payments");
    }
  }

  /** An administrator resolves a cash refund or reconciles an uncertain online refund. */
  @Transactional
  public void resolve(long refundId, boolean completed, long adminId, String note) {
    if (note == null || note.strip().length() < 5) throw invalid("note", "Nhập ghi chú xử lý.");
    Row snapshot = row(refundId);
    Invoice invoice = invoices.get(snapshot.invoiceId());
    bookings.lock(invoice.bookingId());
    invoices.lock(invoice.id());
    Row row = lock(refundId);
    if (!row.status().equals("AWAITING_CONFIRMATION") && !row.status().equals("PROCESSING")) {
      throw new ApiException(ErrorCode.FINANCE_STATUS_CONFLICT);
    }
    audit.admin(
        adminId,
        completed ? "REFUND_RESOLVED_COMPLETED" : "REFUND_RESOLVED_FAILED",
        "REFUND",
        refundId,
        note,
        "status=" + row.status());
    if (completed) {
      // For an online refund an admin can only confirm what the provider reported elsewhere.
      complete(refundId, false, null, null);
    } else {
      setStatus(refundId, "FAILED", null, null, now());
    }
  }

  /** Applies the accounting of a completed refund exactly once (refund, invoice, wallet locked). */
  private void complete(
      long refundId, boolean providerConfirmed, String code, String providerTxnNo) {
    Row r = row(refundId);
    Invoice invoice = invoices.get(r.invoiceId());
    if (!invoice.paid() && r.kind().equals("CUSTOMER_REFUND")) {
      throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    }
    Instant now = now();
    String key = "refund:" + refundId;
    long reversed = 0;
    long workerShare = 0;
    long shortfall = 0;
    if (r.kind().equals("EXCESS_PAYMENT")) {
      if (r.method().equals("VNPAY")) {
        ledger.post(
            new Ledger.Entry("EXCESS_REFUND", key, "Hoàn khoản thanh toán thừa/trùng")
                .invoice(invoice.id())
                .booking(invoice.bookingId())
                .reference("REFUND", refundId)
                .post(LedgerAccount.CUSTOMER_REFUNDS_PAYABLE, -r.amount())
                .post(LedgerAccount.PROVIDER_CLEARING, -r.amount()));
      }
    } else {
      long cumulative = invoice.refundedCommissionable() + r.commissionable();
      long target =
          invoice.commissionableAmount() == 0
              ? 0
              : BigDecimal.valueOf(invoice.commissionAmount())
                  .multiply(BigDecimal.valueOf(cumulative))
                  .divide(
                      BigDecimal.valueOf(invoice.commissionableAmount()), 0, RoundingMode.HALF_UP)
                  .longValueExact();
      reversed =
          Math.max(0, Math.min(target, invoice.commissionAmount()) - invoice.commissionReversed());
      var wallet = wallets.lock(invoice.walletId());
      var entry =
          new Ledger.Entry("REFUND", key, "Hoàn tiền cho khách hàng")
              .wallet(wallet.id())
              .invoice(invoice.id())
              .booking(invoice.bookingId())
              .reference("REFUND", refundId)
              .post(LedgerAccount.PLATFORM_COMMISSION, -reversed);
      if (r.method().equals("VNPAY")) {
        workerShare = r.amount() - reversed;
        var earning =
            db.sql(
                    """
                    SELECT id, remaining_amount FROM worker_earnings
                    WHERE invoice_id = ? AND status IN ('PENDING','HELD') FOR UPDATE
                    """)
                .param(invoice.id())
                .query((rs, n) -> new long[] {rs.getLong(1), rs.getLong(2)})
                .optional();
        long share = workerShare;
        long fromPending = earning.map(e -> Math.min(e[1], share)).orElse(0L);
        long fromAvailable = Math.min(wallet.available(), workerShare - fromPending);
        shortfall = workerShare - fromPending - fromAvailable;
        entry
            .post(LedgerAccount.PROVIDER_CLEARING, -r.amount())
            .post(LedgerAccount.WORKER_PENDING, -fromPending)
            .post(LedgerAccount.WORKER_AVAILABLE, -fromAvailable)
            .post(LedgerAccount.WORKER_DEBT, shortfall);
        if (earning.isPresent() && fromPending > 0) {
          long left = earning.get()[1] - fromPending;
          db.sql(
                  """
                  UPDATE worker_earnings SET remaining_amount = ?,
                    status = CASE WHEN ? = 0 THEN 'REVERSED' ELSE status END WHERE id = ?
                  """)
              .params(left, left, earning.get()[0])
              .update();
        }
      } else {
        // Cash: the worker returned the money; the reversed commission goes back to them.
        long toDebt = Math.min(wallet.debt(), reversed);
        entry
            .post(LedgerAccount.WORKER_DEBT, -toDebt)
            .post(LedgerAccount.WORKER_AVAILABLE, reversed - toDebt);
        if (toDebt > 0) debts.allocate(wallet.id(), toDebt, now);
      }
      ledger.post(entry);
      if (shortfall > 0) {
        debts.open(
            wallet.id(),
            "REFUND_SHORTFALL",
            invoice.bookingId(),
            invoice.id(),
            shortfall,
            now,
            now.plus(policies.current().repaymentPeriod()));
        notifications.wallet(
            wallet.id(),
            null,
            "refund:" + refundId + ":shortfall",
            "Ghi nhận nghĩa vụ hoàn tiền %s ₫ do thu nhập đã được rút"
                .formatted(PaymentCompletion.vnd(shortfall)),
            FinanceNotifications.WALLET);
      }
      invoices.addRefund(invoice.id(), r.amount(), r.commissionable(), reversed, now);
    }
    db.sql(
            """
            UPDATE refunds SET status = 'COMPLETED', provider_confirmed = ?,
              provider_response_code = COALESCE(?, provider_response_code),
              provider_txn_no = COALESCE(?, provider_txn_no), commission_reversed = ?,
              worker_share = ?, shortfall_amount = ?, completed_at = ?, updated_at = ?
            WHERE id = ?
            """)
        .params(
            providerConfirmed,
            code,
            providerTxnNo,
            reversed,
            workerShare,
            shortfall,
            DatabaseUtc.write(now),
            DatabaseUtc.write(now),
            refundId)
        .update();
    notifications.user(
        invoice.customerId(),
        null,
        "refund:" + refundId + ":completed",
        "Đã hoàn %s ₫%s"
            .formatted(
                PaymentCompletion.vnd(r.amount()),
                r.method().equals("VNPAY") && !providerConfirmed ? " (mô phỏng)" : ""),
        "/customer/payments");
    if (r.kind().equals("CUSTOMER_REFUND")) {
      notifications.wallet(
          invoice.walletId(),
          null,
          "refund:" + refundId + ":completed",
          "Đơn dịch vụ đã được hoàn %s ₫".formatted(PaymentCompletion.vnd(r.amount())),
          FinanceNotifications.WALLET);
    }
  }

  @Transactional(readOnly = true)
  public List<RefundView> list(String status) {
    return db.sql(
            "SELECT * FROM refunds WHERE (? IS NULL OR status = ?) ORDER BY id DESC LIMIT 200")
        .params(status, status)
        .query(PaymentReads::refund)
        .list();
  }

  public RefundView view(long id) {
    return db.sql("SELECT * FROM refunds WHERE id = ?")
        .param(id)
        .query(PaymentReads::refund)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  /** Customer/worker side of a refund (ownership checked by the caller). */
  public long invoiceOf(long refundId) {
    return row(refundId).invoiceId();
  }

  private Row row(long id) {
    return db.sql("SELECT * FROM refunds WHERE id = ?")
        .param(id)
        .query(RefundService::map)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private Row lock(long id) {
    return db.sql("SELECT * FROM refunds WHERE id = ? FOR UPDATE")
        .param(id)
        .query(RefundService::map)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private void setStatus(long id, String status, String code, String txnNo, Instant now) {
    db.sql(
            """
            UPDATE refunds SET status = ?, provider_response_code = COALESCE(?, provider_response_code),
              provider_txn_no = COALESCE(?, provider_txn_no), updated_at = ? WHERE id = ?
            """)
        .params(status, code, txnNo, DatabaseUtc.write(now), id)
        .update();
  }

  private static Row map(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
    return new Row(
        rs.getLong("id"),
        rs.getLong("invoice_id"),
        rs.getObject("payment_transaction_id", Long.class),
        rs.getString("kind"),
        rs.getString("method"),
        rs.getLong("amount"),
        rs.getLong("commissionable_amount"),
        rs.getLong("material_amount"),
        rs.getString("status"),
        DatabaseUtc.read(rs, "worker_confirmed_at"),
        DatabaseUtc.read(rs, "customer_confirmed_at"));
  }

  private static ApiException invalid(String field, String message) {
    return new ApiException(ErrorCode.VALIDATION_ERROR, Map.of(field, message));
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
