package com.homerepair.finance.admin;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.service.BookingPayments;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.common.response.PageResponse;
import com.homerepair.finance.ledger.Ledger;
import com.homerepair.finance.ledger.LedgerAccount;
import com.homerepair.finance.payment.Invoice;
import com.homerepair.finance.payment.InvoiceStore;
import com.homerepair.finance.payment.PaymentCompletion;
import com.homerepair.finance.payment.PaymentReads;
import com.homerepair.finance.payment.PaymentTxn;
import com.homerepair.finance.payment.PaymentTxnStore;
import com.homerepair.finance.payment.PaymentViews.CashView;
import com.homerepair.finance.payment.PaymentViews.DisputeView;
import com.homerepair.finance.payment.PaymentViews.RefundView;
import com.homerepair.finance.policy.FinancePolicyService;
import com.homerepair.finance.support.FinanceAudit;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.wallet.DebtBook;
import com.homerepair.finance.wallet.FinanceEligibility;
import com.homerepair.finance.wallet.Standing;
import com.homerepair.finance.wallet.Wallet;
import com.homerepair.finance.wallet.WalletService;
import com.homerepair.finance.wallet.WalletStore;
import com.homerepair.user.entity.User;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Financial administration. Administrators never overwrite balances or delete history: every
 * correction is a compensating ledger entry with a mandatory reason and an audit record.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class AdminFinanceService {

  // --- read models -------------------------------------------------------------------------------

  public record Overview(
      long commissionEarned,
      long commissionOutstanding,
      long commissionCollected,
      long commissionReversed,
      long withdrawalFees,
      long refundedToCustomers,
      long customerRefundsPayable,
      long pendingWorkerEarnings,
      long availableWorkerFunds,
      long lockedWorkerFunds,
      long workerDeposits,
      long outstandingDebt,
      long overdueDebt,
      long simulatedPayoutObligations,
      long withdrawalsInProgress,
      long paidOnline,
      long paidCash,
      long invoicesUnpaid,
      long invoicesPaid,
      long openDisputes,
      long pendingRefunds,
      long cashToReview,
      long pendingOnline,
      String providerMode,
      List<MonthRevenue> months) {}

  public record MonthRevenue(String month, long payments, long gross, long commission) {}

  public record PaymentRow(
      long invoiceId,
      long bookingId,
      String requestTitle,
      String customerName,
      String workerName,
      String status,
      String paymentMethod,
      long totalAmount,
      long commissionAmount,
      long paidAmount,
      long refundedAmount,
      String receiptNumber,
      Instant issuedAt,
      Instant paidAt) {}

  public record PaymentDetail(
      PaymentRow payment,
      Invoice invoice,
      List<PaymentTxn> attempts,
      CashView cash,
      List<RefundView> refunds,
      List<DisputeView> disputes,
      List<WalletService.Transaction> ledger,
      List<ProviderEvent> providerEvents) {}

  public record ProviderEvent(
      long id,
      String txnRef,
      String kind,
      boolean signatureValid,
      String outcome,
      Instant createdAt) {}

  public record WalletRow(
      long walletId,
      long profileId,
      String workerName,
      String email,
      String status,
      long available,
      long pending,
      long deposit,
      long locked,
      long debt,
      long reserved,
      long overdue,
      boolean restricted) {}

  public record WalletDetail(
      WalletRow wallet,
      WalletService.Summary summary,
      List<DebtBook.Debt> debts,
      List<WalletService.Transaction> ledger) {}

  public record DebtRow(
      long id,
      long walletId,
      String workerName,
      String kind,
      Long bookingId,
      long originalAmount,
      long outstandingAmount,
      String status,
      Instant dueAt,
      boolean overdue,
      Instant createdAt) {}

  public record DepositRow(
      long id,
      long walletId,
      String workerName,
      long amount,
      String status,
      long appliedToDebt,
      long creditedToDeposit,
      String txnRef,
      String providerMode,
      Instant createdAt,
      Instant completedAt) {}

  public record EarningRow(
      long id,
      long walletId,
      String workerName,
      long bookingId,
      long amount,
      long remainingAmount,
      String status,
      Instant settleAfter,
      Instant settledAt,
      String holdReason) {}

  public record AuditRow(
      long id,
      String actorName,
      String actorRole,
      String action,
      String targetType,
      Long targetId,
      String reason,
      String details,
      Instant createdAt) {}

  public record Integrity(
      boolean consistent, List<String> problems, long checkedWallets, long checkedTransactions) {}

  /** A compensating balance correction. */
  public record Adjustment(String bucket, String direction, Long amount, String reason) {}

  private final JdbcClient db;
  private final WalletStore wallets;
  private final WalletService walletReads;
  private final FinanceEligibility eligibility;
  private final FinancePolicyService policies;
  private final DebtBook debts;
  private final Ledger ledger;
  private final InvoiceStore invoices;
  private final PaymentTxnStore txns;
  private final PaymentReads reads;
  private final PaymentCompletion completion;
  private final BookingPayments bookings;
  private final FinanceAudit audit;
  private final FinanceNotifications notifications;
  private final com.homerepair.finance.vnpay.PaymentGateway gateway;
  private final com.homerepair.finance.payment.RefundService refunds;
  private final Clock clock;

  public AdminFinanceService(
      JdbcClient db,
      WalletStore wallets,
      WalletService walletReads,
      FinanceEligibility eligibility,
      FinancePolicyService policies,
      DebtBook debts,
      Ledger ledger,
      InvoiceStore invoices,
      PaymentTxnStore txns,
      PaymentReads reads,
      PaymentCompletion completion,
      BookingPayments bookings,
      FinanceAudit audit,
      FinanceNotifications notifications,
      com.homerepair.finance.vnpay.PaymentGateway gateway,
      com.homerepair.finance.payment.RefundService refunds,
      Clock clock) {
    this.db = db;
    this.wallets = wallets;
    this.walletReads = walletReads;
    this.eligibility = eligibility;
    this.policies = policies;
    this.debts = debts;
    this.ledger = ledger;
    this.invoices = invoices;
    this.txns = txns;
    this.reads = reads;
    this.completion = completion;
    this.bookings = bookings;
    this.audit = audit;
    this.notifications = notifications;
    this.gateway = gateway;
    this.refunds = refunds;
    this.clock = clock;
  }

  // --- overview ----------------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public Overview overview() {
    long earned = accountBalance(LedgerAccount.PLATFORM_COMMISSION);
    long outstandingCommission =
        sum(
            "SELECT COALESCE(SUM(outstanding_amount),0) FROM worker_debts WHERE status='OPEN' AND kind='COMMISSION'");
    var walletSums =
        db.sql(
                """
                SELECT COALESCE(SUM(available_balance),0), COALESCE(SUM(pending_balance),0),
                  COALESCE(SUM(deposit_balance),0), COALESCE(SUM(locked_balance),0),
                  COALESCE(SUM(debt_balance),0) FROM worker_wallets
                """)
            .query((rs, n) ->
                new long[] {
                  rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getLong(5)
                })
            .single();
    Instant now = clock.instant();
    long overdue =
        db.sql(
                "SELECT COALESCE(SUM(outstanding_amount),0) FROM worker_debts WHERE status='OPEN' AND due_at < ?")
            .param(DatabaseUtc.write(now))
            .query(Long.class)
            .single();
    var months =
        db.sql(
                """
                SELECT DATE_FORMAT(CONVERT_TZ(paid_at, '+00:00', '+07:00'), '%Y-%m') AS month,
                  COUNT(*), SUM(total_amount), SUM(commission_amount - commission_reversed)
                FROM booking_invoices WHERE status = 'PAID' AND paid_at >= ?
                GROUP BY month ORDER BY month
                """)
            .param(DatabaseUtc.write(now.minus(186, ChronoUnit.DAYS)))
            .query((rs, n) ->
                new MonthRevenue(rs.getString(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)))
            .list();
    long withdrawalsInProgress =
        sum(
            "SELECT COALESCE(SUM(amount),0) FROM withdrawal_requests WHERE status IN ('REQUESTED','APPROVED','PROCESSING','UNCERTAIN')");
    return new Overview(
        earned,
        outstandingCommission,
        earned - outstandingCommission,
        sum("SELECT COALESCE(SUM(commission_reversed),0) FROM booking_invoices"),
        accountBalance(LedgerAccount.PLATFORM_FEES),
        sum(
            "SELECT COALESCE(SUM(amount),0) FROM refunds WHERE status='COMPLETED' AND kind='CUSTOMER_REFUND'"),
        accountBalance(LedgerAccount.CUSTOMER_REFUNDS_PAYABLE),
        walletSums[1],
        walletSums[0],
        walletSums[3],
        walletSums[2],
        walletSums[4],
        overdue,
        walletSums[0] + walletSums[1] + walletSums[3],
        withdrawalsInProgress,
        sum(
            "SELECT COALESCE(SUM(paid_amount),0) FROM booking_invoices WHERE status='PAID' AND payment_method='VNPAY'"),
        sum(
            "SELECT COALESCE(SUM(paid_amount),0) FROM booking_invoices WHERE status='PAID' AND payment_method='CASH'"),
        sum(
            "SELECT COUNT(*) FROM booking_invoices WHERE status IN ('UNPAID','PENDING_ONLINE','PENDING_CASH','DISPUTED')"),
        sum("SELECT COUNT(*) FROM booking_invoices WHERE status='PAID'"),
        sum("SELECT COUNT(*) FROM payment_disputes WHERE status='OPEN'"),
        sum(
            "SELECT COUNT(*) FROM refunds WHERE status IN ('PENDING','PROCESSING','AWAITING_CONFIRMATION','FAILED')"),
        sum(
            "SELECT COUNT(*) FROM cash_payments WHERE status='MISMATCH' OR (status='AWAITING' AND escalated_at IS NOT NULL)"),
        sum("SELECT COUNT(*) FROM payment_transactions WHERE status='PENDING'"),
        gateway.mode(),
        months);
  }

  // --- payments ----------------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public PageResponse<PaymentRow> payments(
      String status, String method, String q, int page, int size) {
    if (page < 0 || size < 1 || size > 100) throw new ApiException(ErrorCode.VALIDATION_ERROR);
    String where =
        """
        WHERE (:status IS NULL OR i.status = :status) AND (:method IS NULL OR i.payment_method = :method)
          AND (:q IS NULL OR r.title LIKE :q OR c.full_name LIKE :q OR i.receipt_number LIKE :q)
        """;
    String pattern = q == null || q.isBlank() ? null : "%" + q.strip().replace("%", "") + "%";
    long total =
        db.sql("SELECT COUNT(*) " + PAYMENT_FROM + where)
            .param("status", status)
            .param("method", method)
            .param("q", pattern)
            .query(Long.class)
            .single();
    var items =
        db.sql(
                PAYMENT_SELECT
                    + PAYMENT_FROM
                    + where
                    + " ORDER BY i.id DESC LIMIT :limit OFFSET :offset")
            .param("status", status)
            .param("method", method)
            .param("q", pattern)
            .param("limit", size)
            .param("offset", (long) page * size)
            .query(AdminFinanceService::payment)
            .list();
    return new PageResponse<>(items, page, size, total, (int) ((total + size - 1) / size));
  }

  @Transactional(readOnly = true)
  public PaymentDetail payment(long invoiceId) {
    var row =
        db.sql(PAYMENT_SELECT + PAYMENT_FROM + " WHERE i.id = :id")
            .param("id", invoiceId)
            .query(AdminFinanceService::payment)
            .optional()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    var invoice = invoices.get(invoiceId);
    var attempts = txns.forInvoice(invoiceId);
    var ledgerRows =
        db.sql(
                """
                SELECT t.id, t.type, t.description, t.reason, t.booking_id, t.invoice_id,
                  t.reference_type, t.reference_id, t.created_at, NULL AS request_id, NULL AS title,
                  SUM(CASE WHEN p.account = 'WORKER_AVAILABLE' THEN p.credit - p.debit ELSE 0 END) AS d_available,
                  SUM(CASE WHEN p.account = 'WORKER_PENDING' THEN p.credit - p.debit ELSE 0 END) AS d_pending,
                  SUM(CASE WHEN p.account = 'WORKER_DEPOSIT' THEN p.credit - p.debit ELSE 0 END) AS d_deposit,
                  SUM(CASE WHEN p.account = 'WORKER_LOCKED' THEN p.credit - p.debit ELSE 0 END) AS d_locked,
                  SUM(CASE WHEN p.account = 'WORKER_DEBT' THEN p.debit - p.credit ELSE 0 END) AS d_debt
                FROM ledger_transactions t JOIN ledger_postings p ON p.transaction_id = t.id
                WHERE t.invoice_id = ? GROUP BY t.id ORDER BY t.id
                """)
            .param(invoiceId)
            .query((rs, n) ->
                new WalletService.Transaction(
                    rs.getLong("id"),
                    rs.getString("type"),
                    rs.getString("description"),
                    rs.getString("reason"),
                    rs.getObject("booking_id", Long.class),
                    null,
                    null,
                    rs.getObject("invoice_id", Long.class),
                    rs.getString("reference_type"),
                    rs.getObject("reference_id", Long.class),
                    rs.getLong("d_available"),
                    rs.getLong("d_pending"),
                    rs.getLong("d_deposit"),
                    rs.getLong("d_locked"),
                    rs.getLong("d_debt"),
                    DatabaseUtc.read(rs, "created_at")))
            .list();
    List<ProviderEvent> events = new ArrayList<>();
    for (var t : attempts) {
      events.addAll(providerEvents(t.txnRef()));
    }
    return new PaymentDetail(
        row,
        invoice,
        attempts,
        reads.latestCash(invoiceId).orElse(null),
        reads.refunds(invoiceId),
        reads.disputes(invoiceId),
        ledgerRows,
        events);
  }

  public List<ProviderEvent> providerEvents(String txnRef) {
    return db.sql(
            "SELECT id, txn_ref, kind, signature_valid, outcome, created_at FROM payment_provider_events WHERE txn_ref = ? ORDER BY id")
        .param(txnRef)
        .query((rs, n) ->
            new ProviderEvent(
                rs.getLong(1),
                rs.getString(2),
                rs.getString(3),
                rs.getBoolean(4),
                rs.getString(5),
                DatabaseUtc.read(rs, "created_at")))
        .list();
  }

  /** Resolves a cash payment discrepancy: confirm the full payment, or reject it. */
  public void resolveCash(User admin, long invoiceId, boolean paid, String reason) {
    requireReason(reason);
    var snapshot = invoices.get(invoiceId);
    bookings.lock(snapshot.bookingId());
    Invoice invoice = invoices.lock(invoiceId);
    var cash =
        db.sql(
                "SELECT * FROM cash_payments WHERE invoice_id = ? AND status IN ('AWAITING','MISMATCH') FOR UPDATE")
            .param(invoiceId)
            .query((rs, n) -> new long[] {rs.getLong("id")})
            .optional()
            .orElseThrow(() -> new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT));
    if (!invoice.status().equals("PENDING_CASH")) {
      throw new ApiException(ErrorCode.PAYMENT_STATUS_CONFLICT);
    }
    Instant now = now();
    db.sql(
            """
            UPDATE cash_payments SET status = ?, resolved_by_id = ?, resolution_note = ?,
              resolved_at = ? WHERE id = ?
            """)
        .params(
            paid ? "CONFIRMED" : "REJECTED",
            admin.getId(),
            reason.strip(),
            DatabaseUtc.write(now),
            cash[0])
        .update();
    audit.admin(
        admin.getId(),
        paid ? "CASH_CONFIRMED_BY_ADMIN" : "CASH_REJECTED_BY_ADMIN",
        "INVOICE",
        invoiceId,
        reason,
        "amount=" + invoice.totalAmount());
    if (paid) {
      completion.finalize(invoice, "CASH", Actor.admin(admin), now);
    } else {
      invoices.status(invoiceId, "UNPAID", null, now);
      notifications.user(
          invoice.customerId(),
          admin.getId(),
          "cash:" + cash[0] + ":rejected",
          "Thanh toán tiền mặt chưa được ghi nhận – vui lòng thanh toán lại",
          "/customer/payments");
    }
  }

  /**
   * Creates a customer refund on a paid invoice. Returns its id; an online refund must then be
   * executed (outside this transaction).
   */
  public long createRefund(
      User admin, long invoiceId, com.homerepair.finance.payment.RefundService.Request request) {
    return refunds.create(invoiceId, request, null, admin.getId());
  }

  /** Fixes the final amount of a booking stuck in DISPUTED (partial completion etc.). */
  public void resolveBookingDispute(
      User admin, long bookingId, long labor, long material, boolean inspectionOnly, String note) {
    requireReason(note);
    if (labor < 0 || material < 0) throw new ApiException(ErrorCode.VALIDATION_ERROR);
    bookings.resolveDispute(
        bookingId, labor, material, inspectionOnly, note.strip(), Actor.admin(admin));
    audit.admin(
        admin.getId(),
        "BOOKING_DISPUTE_RESOLVED",
        "BOOKING",
        bookingId,
        note,
        "labor=%d, material=%d, inspectionOnly=%s".formatted(labor, material, inspectionOnly));
  }

  /** Disputed bookings waiting for a financial resolution. */
  @Transactional(readOnly = true)
  public List<Map<String, Object>> disputedBookings() {
    return db.sql(
            """
            SELECT b.id AS bookingId, r.title AS requestTitle, b.labor_cost AS laborCost,
              b.material_cost AS materialCost, b.inspection_fee AS inspectionFee,
              b.closure_note AS reason, b.closed_at AS openedAt, c.full_name AS customerName,
              u.full_name AS workerName
            FROM bookings b JOIN service_requests r ON r.id = b.service_request_id
            JOIN users c ON c.id = b.customer_id
            JOIN worker_profiles p ON p.id = b.worker_profile_id JOIN users u ON u.id = p.user_id
            WHERE b.status = 'DISPUTED' ORDER BY b.id DESC LIMIT 200
            """)
        .query()
        .listOfRows();
  }

  // --- wallets -----------------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public PageResponse<WalletRow> wallets(String q, boolean restrictedOnly, int page, int size) {
    if (page < 0 || size < 1 || size > 100) throw new ApiException(ErrorCode.VALIDATION_ERROR);
    String pattern = q == null || q.isBlank() ? null : "%" + q.strip().replace("%", "") + "%";
    var all =
        db.sql(
                WALLET_SELECT
                    + " WHERE (:q IS NULL OR u.full_name LIKE :q OR u.email LIKE :q) ORDER BY w.id DESC")
            .param("q", pattern)
            .param("now", DatabaseUtc.write(clock.instant()))
            .query(this::walletRow)
            .list();
    var filtered = restrictedOnly ? all.stream().filter(WalletRow::restricted).toList() : all;
    int from = Math.min(page * size, filtered.size());
    int to = Math.min(from + size, filtered.size());
    return new PageResponse<>(
        filtered.subList(from, to),
        page,
        size,
        filtered.size(),
        (filtered.size() + size - 1) / size);
  }

  @Transactional(readOnly = true)
  public WalletDetail wallet(long walletId) {
    var row =
        db.sql(WALLET_SELECT + " WHERE w.id = :id")
            .param("id", walletId)
            .param("now", DatabaseUtc.write(clock.instant()))
            .query(this::walletRow)
            .optional()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    Wallet wallet = wallets.get(walletId);
    return new WalletDetail(
        row,
        walletReads.summary(wallet),
        debts.list(walletId, false),
        walletReads.transactions(walletId, null, null, null, 0, 50).items());
  }

  /** Compensating correction of a wallet bucket; never creates a negative balance. */
  public WalletDetail adjust(User admin, long walletId, Adjustment a) {
    requireReason(a.reason());
    if (a.amount() == null || a.amount() <= 0 || a.amount() > 100_000_000) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("amount", "Số tiền không hợp lệ."));
    }
    boolean increase = "INCREASE".equals(a.direction());
    if (!increase && !"DECREASE".equals(a.direction())) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("direction", "Chọn tăng hoặc giảm."));
    }
    LedgerAccount account =
        switch (a.bucket() == null ? "" : a.bucket()) {
          case "AVAILABLE" -> LedgerAccount.WORKER_AVAILABLE;
          case "DEPOSIT" -> LedgerAccount.WORKER_DEPOSIT;
          case "DEBT" -> LedgerAccount.WORKER_DEBT;
          default ->
              throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("bucket", "Chọn số dư."));
        };
    var wallet = wallets.lock(walletId);
    long amount = a.amount();
    long current =
        switch (account) {
          case WORKER_AVAILABLE -> wallet.available();
          case WORKER_DEPOSIT -> wallet.deposit();
          default -> wallet.debt();
        };
    if (!increase && amount > current) {
      throw new ApiException(
          ErrorCode.INSUFFICIENT_BALANCE,
          Map.of(
              "amount",
              "Không thể giảm quá số dư hiện tại (" + PaymentCompletion.vnd(current) + " ₫)."));
    }
    long change = increase ? amount : -amount;
    Instant now = now();
    String key = "adjust:" + walletId + ":" + now.toEpochMilli() + ":" + admin.getId();
    // Credit-normal worker accounts grow when the platform absorbs the cost (adjustment debit);
    // debt grows when the platform books a receivable against an adjustment credit.
    long counter = account == LedgerAccount.WORKER_DEBT ? -change : change;
    ledger.post(
        new Ledger.Entry("ADMIN_ADJUSTMENT", key, "Điều chỉnh bù trừ bởi quản trị viên")
            .wallet(walletId)
            .reason(a.reason().strip())
            .actor(admin.getId(), "ADMIN")
            .post(account, change)
            .post(LedgerAccount.PLATFORM_ADJUSTMENTS, counter));
    if (account == LedgerAccount.WORKER_DEBT) {
      if (increase) {
        debts.open(
            walletId,
            "ADJUSTMENT",
            null,
            null,
            amount,
            now,
            now.plus(policies.current().repaymentPeriod()));
      } else {
        debts.allocate(walletId, amount, now);
      }
    }
    audit.admin(
        admin.getId(),
        "WALLET_ADJUSTED",
        "WALLET",
        walletId,
        a.reason(),
        "%s %s %d".formatted(a.bucket(), a.direction(), amount));
    notifications.wallet(
        walletId,
        admin.getId(),
        key,
        "Ví của bạn có một điều chỉnh từ quản trị viên",
        FinanceNotifications.WALLET);
    return wallet(walletId);
  }

  public WalletDetail setFrozen(User admin, long walletId, boolean frozen, String reason) {
    requireReason(reason);
    var wallet = wallets.lock(walletId);
    if (wallet.frozen() == frozen) throw new ApiException(ErrorCode.FINANCE_STATUS_CONFLICT);
    wallets.setStatus(walletId, frozen ? "FROZEN" : "ACTIVE", frozen ? reason.strip() : null);
    audit.admin(
        admin.getId(),
        frozen ? "WALLET_FROZEN" : "WALLET_UNFROZEN",
        "WALLET",
        walletId,
        reason,
        null);
    notifications.wallet(
        walletId,
        admin.getId(),
        "wallet:" + walletId + ":" + (frozen ? "frozen" : "active") + ":" + now().toEpochMilli(),
        frozen ? "Ví của bạn đã bị tạm khóa" : "Ví của bạn đã được mở khóa",
        FinanceNotifications.WALLET);
    return wallet(walletId);
  }

  /** Admin-controlled refund of unused deposit funds (simulated payout). */
  public WalletDetail refundDeposit(User admin, long walletId, long amount, String reason) {
    requireReason(reason);
    var wallet = wallets.lock(walletId);
    if (amount <= 0 || amount > wallet.deposit()) {
      throw new ApiException(
          ErrorCode.INSUFFICIENT_BALANCE,
          Map.of("amount", "Tối đa " + PaymentCompletion.vnd(wallet.deposit()) + " ₫."));
    }
    var key = new GeneratedKeyHolder();
    Instant now = now();
    db.sql(
            "INSERT INTO deposit_refunds (wallet_id, amount, reason, admin_id, created_at) VALUES (?,?,?,?,?)")
        .params(walletId, amount, reason.strip(), admin.getId(), DatabaseUtc.write(now))
        .update(key);
    long id = key.getKey().longValue();
    ledger.post(
        new Ledger.Entry("DEPOSIT_REFUND", "deposit-refund:" + id, "Hoàn tiền ký quỹ (mô phỏng)")
            .wallet(walletId)
            .reference("DEPOSIT_REFUND", id)
            .reason(reason.strip())
            .actor(admin.getId(), "ADMIN")
            .post(LedgerAccount.WORKER_DEPOSIT, -amount)
            .post(LedgerAccount.PROVIDER_CLEARING, -amount));
    audit.admin(admin.getId(), "DEPOSIT_REFUNDED", "WALLET", walletId, reason, "amount=" + amount);
    notifications.wallet(
        walletId,
        admin.getId(),
        "deposit-refund:" + id,
        "Đã hoàn %s ₫ tiền nạp chưa sử dụng (mô phỏng)".formatted(PaymentCompletion.vnd(amount)),
        FinanceNotifications.WALLET);
    return wallet(walletId);
  }

  // --- lists -------------------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public List<DebtRow> debts(boolean overdueOnly) {
    Instant now = clock.instant();
    return db.sql(
            """
            SELECT d.*, u.full_name FROM worker_debts d
            JOIN worker_wallets w ON w.id = d.wallet_id
            JOIN worker_profiles p ON p.id = w.worker_profile_id JOIN users u ON u.id = p.user_id
            WHERE d.status = 'OPEN' AND (? = FALSE OR d.due_at < ?)
            ORDER BY d.due_at, d.id LIMIT 300
            """)
        .params(overdueOnly, DatabaseUtc.write(now))
        .query((rs, n) -> {
          Instant due = DatabaseUtc.read(rs, "due_at");
          return new DebtRow(
              rs.getLong("id"),
              rs.getLong("wallet_id"),
              rs.getString("full_name"),
              rs.getString("kind"),
              rs.getObject("booking_id", Long.class),
              rs.getLong("original_amount"),
              rs.getLong("outstanding_amount"),
              rs.getString("status"),
              due,
              due.isBefore(now),
              DatabaseUtc.read(rs, "created_at"));
        })
        .list();
  }

  @Transactional(readOnly = true)
  public List<DepositRow> deposits(String status) {
    return db.sql(
            """
            SELECT d.*, u.full_name, t.txn_ref, t.provider_mode FROM wallet_deposits d
            JOIN worker_wallets w ON w.id = d.wallet_id
            JOIN worker_profiles p ON p.id = w.worker_profile_id JOIN users u ON u.id = p.user_id
            LEFT JOIN payment_transactions t ON t.deposit_id = d.id
            WHERE (? IS NULL OR d.status = ?) ORDER BY d.id DESC LIMIT 300
            """)
        .params(status, status)
        .query((rs, n) ->
            new DepositRow(
                rs.getLong("id"),
                rs.getLong("wallet_id"),
                rs.getString("full_name"),
                rs.getLong("amount"),
                rs.getString("status"),
                rs.getLong("applied_to_debt"),
                rs.getLong("credited_to_deposit"),
                rs.getString("txn_ref"),
                rs.getString("provider_mode"),
                DatabaseUtc.read(rs, "created_at"),
                DatabaseUtc.read(rs, "completed_at")))
        .list();
  }

  @Transactional(readOnly = true)
  public List<EarningRow> earnings(String status) {
    return db.sql(
            """
            SELECT e.*, u.full_name FROM worker_earnings e
            JOIN worker_wallets w ON w.id = e.wallet_id
            JOIN worker_profiles p ON p.id = w.worker_profile_id JOIN users u ON u.id = p.user_id
            WHERE (? IS NULL OR e.status = ?) ORDER BY e.settle_after DESC, e.id DESC LIMIT 300
            """)
        .params(status, status)
        .query((rs, n) ->
            new EarningRow(
                rs.getLong("id"),
                rs.getLong("wallet_id"),
                rs.getString("full_name"),
                rs.getLong("booking_id"),
                rs.getLong("amount"),
                rs.getLong("remaining_amount"),
                rs.getString("status"),
                DatabaseUtc.read(rs, "settle_after"),
                DatabaseUtc.read(rs, "settled_at"),
                rs.getString("hold_reason")))
        .list();
  }

  /** Online attempts that are unresolved or need attention. */
  @Transactional(readOnly = true)
  public List<PaymentTxn> reconciliation() {
    return db.sql(
            """
            SELECT * FROM payment_transactions
            WHERE status IN ('PENDING','EXPIRED','MISMATCHED') OR excess_amount > 0
            ORDER BY id DESC LIMIT 200
            """)
        .query((rs, n) -> txns.get(rs.getLong("id")))
        .list();
  }

  @Transactional(readOnly = true)
  public PageResponse<AuditRow> audit(String targetType, int page, int size) {
    if (page < 0 || size < 1 || size > 100) throw new ApiException(ErrorCode.VALIDATION_ERROR);
    long total =
        db.sql("SELECT COUNT(*) FROM finance_audit_logs WHERE (? IS NULL OR target_type = ?)")
            .params(targetType, targetType)
            .query(Long.class)
            .single();
    var items =
        db.sql(
                """
                SELECT a.*, u.full_name FROM finance_audit_logs a LEFT JOIN users u ON u.id = a.actor_id
                WHERE (? IS NULL OR a.target_type = ?) ORDER BY a.id DESC LIMIT ? OFFSET ?
                """)
            .params(targetType, targetType, size, (long) page * size)
            .query((rs, n) ->
                new AuditRow(
                    rs.getLong("id"),
                    rs.getString("full_name"),
                    rs.getString("actor_role"),
                    rs.getString("action"),
                    rs.getString("target_type"),
                    rs.getObject("target_id", Long.class),
                    rs.getString("reason"),
                    rs.getString("details"),
                    DatabaseUtc.read(rs, "created_at")))
            .list();
    return new PageResponse<>(items, page, size, total, (int) ((total + size - 1) / size));
  }

  /**
   * Verifies the ledger: every journal entry balances, every cached wallet balance equals its
   * ledger account, debt rows match the debt balance and reservations match the reserved amount.
   */
  @Transactional(readOnly = true)
  public Integrity integrity() {
    List<String> problems = new ArrayList<>();
    db.sql(
            "SELECT transaction_id FROM ledger_postings GROUP BY transaction_id HAVING SUM(debit) <> SUM(credit) LIMIT 20")
        .query(Long.class)
        .list()
        .forEach(id -> problems.add("Bút toán #" + id + " không cân bằng"));
    db.sql(
            """
            SELECT w.id,
              w.available_balance - COALESCE(SUM(CASE WHEN p.account='WORKER_AVAILABLE' THEN p.credit-p.debit END),0),
              w.pending_balance - COALESCE(SUM(CASE WHEN p.account='WORKER_PENDING' THEN p.credit-p.debit END),0),
              w.deposit_balance - COALESCE(SUM(CASE WHEN p.account='WORKER_DEPOSIT' THEN p.credit-p.debit END),0),
              w.locked_balance - COALESCE(SUM(CASE WHEN p.account='WORKER_LOCKED' THEN p.credit-p.debit END),0),
              w.debt_balance - COALESCE(SUM(CASE WHEN p.account='WORKER_DEBT' THEN p.debit-p.credit END),0)
            FROM worker_wallets w LEFT JOIN ledger_postings p ON p.wallet_id = w.id
            GROUP BY w.id
            """)
        .query((rs, n) -> {
          for (int i = 2; i <= 6; i++) {
            if (rs.getLong(i) != 0) {
              problems.add(
                  "Ví #%d: số dư lưu đệm lệch sổ cái (%s)"
                      .formatted(
                          rs.getLong(1),
                          new String[] {
                                "", "", "khả dụng", "chờ đối soát", "ký quỹ", "tạm khóa", "công nợ"
                              }
                              [i]));
            }
          }
          return null;
        })
        .list();
    db.sql(
            """
            SELECT w.id FROM worker_wallets w
            WHERE w.debt_balance <> (SELECT COALESCE(SUM(outstanding_amount),0) FROM worker_debts d
                                     WHERE d.wallet_id = w.id AND d.status = 'OPEN')
               OR w.reserved_commission <> (SELECT COALESCE(SUM(amount),0) FROM commission_reservations c
                                            WHERE c.wallet_id = w.id AND c.status = 'ACTIVE')
            """)
        .query(Long.class)
        .list()
        .forEach(id ->
            problems.add("Ví #" + id + ": công nợ hoặc giữ chỗ hoa hồng không khớp chi tiết"));
    return new Integrity(
        problems.isEmpty(),
        problems,
        sum("SELECT COUNT(*) FROM worker_wallets"),
        sum("SELECT COUNT(*) FROM ledger_transactions"));
  }

  // --- helpers -----------------------------------------------------------------------------------

  private long accountBalance(LedgerAccount account) {
    long net =
        db.sql("SELECT COALESCE(SUM(debit - credit),0) FROM ledger_postings WHERE account = ?")
            .param(account.name())
            .query(Long.class)
            .single();
    return account.debitNormal() ? net : -net;
  }

  private long sum(String sql) {
    return db.sql(sql).query(Long.class).single();
  }

  private static void requireReason(String reason) {
    if (reason == null || reason.strip().length() < 10 || reason.strip().length() > 500) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("reason", "Nhập lý do (10–500 ký tự)."));
    }
  }

  private WalletRow walletRow(ResultSet rs, int n) throws SQLException {
    var wallet = wallets.get(rs.getLong("id"));
    Standing standing = eligibility.standing(wallet, policies.current());
    return new WalletRow(
        wallet.id(),
        wallet.profileId(),
        rs.getString("full_name"),
        rs.getString("email"),
        wallet.status(),
        wallet.available(),
        wallet.pending(),
        wallet.deposit(),
        wallet.locked(),
        wallet.debt(),
        wallet.reserved(),
        standing.overdueDebt(),
        standing.restricted());
  }

  private static final String WALLET_SELECT =
      """
      SELECT w.id, u.full_name, u.email, :now AS now_marker FROM worker_wallets w
      JOIN worker_profiles p ON p.id = w.worker_profile_id JOIN users u ON u.id = p.user_id
      """;

  private static final String PAYMENT_SELECT =
      """
      SELECT i.*, r.title, c.full_name AS customer_name, u.full_name AS worker_name
      """;

  private static final String PAYMENT_FROM =
      """
      FROM booking_invoices i JOIN bookings b ON b.id = i.booking_id
      JOIN service_requests r ON r.id = b.service_request_id
      JOIN users c ON c.id = i.customer_id
      JOIN worker_profiles p ON p.id = b.worker_profile_id JOIN users u ON u.id = p.user_id
      """;

  private static PaymentRow payment(ResultSet rs, int n) throws SQLException {
    return new PaymentRow(
        rs.getLong("id"),
        rs.getLong("booking_id"),
        rs.getString("title"),
        rs.getString("customer_name"),
        rs.getString("worker_name"),
        rs.getString("status"),
        rs.getString("payment_method"),
        rs.getLong("total_amount"),
        rs.getLong("commission_amount"),
        rs.getLong("paid_amount"),
        rs.getLong("refunded_amount"),
        rs.getString("receipt_number"),
        DatabaseUtc.read(rs, "issued_at"),
        DatabaseUtc.read(rs, "paid_at"));
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
