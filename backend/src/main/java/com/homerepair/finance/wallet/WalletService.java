package com.homerepair.finance.wallet;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.common.response.PageResponse;
import com.homerepair.finance.policy.FinancePolicy;
import com.homerepair.finance.policy.FinancePolicyService;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read models of a worker wallet: overview, ledger history, debts and income statistics. */
@Service
@Transactional(readOnly = true)
public class WalletService {

  static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

  public record Summary(
      long walletId,
      String status,
      String statusReason,
      Balances balances,
      Standing standing,
      PolicyInfo policy,
      long pendingEarningsCount,
      long activeReservations,
      long openDebts,
      Instant createdAt) {}

  public record Balances(
      long available, long pending, long deposit, long locked, long debt, long reserved) {}

  public record PolicyInfo(
      long id,
      BigDecimal commissionRate,
      long debtLimit,
      int debtRepaymentDays,
      long minDeposit,
      long minWithdrawal,
      int settlementHours,
      long withdrawalFee) {
    static PolicyInfo of(FinancePolicy p) {
      return new PolicyInfo(
          p.id(),
          p.commissionRate(),
          p.debtLimit(),
          p.debtRepaymentDays(),
          p.minDeposit(),
          p.minWithdrawal(),
          p.settlementHours(),
          p.withdrawalFee());
    }
  }

  /** A ledger entry as it affected this wallet (natural balance changes per bucket). */
  public record Transaction(
      long id,
      String type,
      String description,
      String reason,
      Long bookingId,
      Long requestId,
      String requestTitle,
      Long invoiceId,
      String referenceType,
      Long referenceId,
      long available,
      long pending,
      long deposit,
      long locked,
      long debt,
      Instant createdAt) {}

  public record MonthIncome(
      String month,
      long jobs,
      long gross,
      long commission,
      long net,
      long online,
      long cash,
      long refunded) {}

  public record Earnings(
      LocalDate from,
      LocalDate to,
      long jobs,
      long gross,
      long commission,
      long net,
      long onlineGross,
      long cashGross,
      long refunded,
      long pendingEarnings,
      long settledEarnings,
      List<MonthIncome> months,
      List<RecentJob> recent) {}

  public record RecentJob(
      long bookingId,
      String requestTitle,
      String method,
      long total,
      long commission,
      long net,
      String earningStatus,
      Instant paidAt) {}

  private final JdbcClient db;
  private final WalletStore wallets;
  private final FinanceEligibility eligibility;
  private final FinancePolicyService policies;
  private final DebtBook debts;
  private final Clock clock;

  public WalletService(
      JdbcClient db,
      WalletStore wallets,
      FinanceEligibility eligibility,
      FinancePolicyService policies,
      DebtBook debts,
      Clock clock) {
    this.db = db;
    this.wallets = wallets;
    this.eligibility = eligibility;
    this.policies = policies;
    this.debts = debts;
    this.clock = clock;
  }

  public Summary summary(Wallet wallet) {
    var policy = policies.current();
    long pending =
        count(
            "SELECT COUNT(*) FROM worker_earnings WHERE wallet_id = ? AND status IN ('PENDING','HELD')",
            wallet.id());
    long reservations =
        count(
            "SELECT COUNT(*) FROM commission_reservations WHERE wallet_id = ? AND status = 'ACTIVE'",
            wallet.id());
    long open =
        count(
            "SELECT COUNT(*) FROM worker_debts WHERE wallet_id = ? AND status = 'OPEN'",
            wallet.id());
    return new Summary(
        wallet.id(),
        wallet.status(),
        wallet.statusReason(),
        new Balances(
            wallet.available(),
            wallet.pending(),
            wallet.deposit(),
            wallet.locked(),
            wallet.debt(),
            wallet.reserved()),
        eligibility.standing(wallet, policy),
        PolicyInfo.of(policy),
        pending,
        reservations,
        open,
        wallet.createdAt());
  }

  public PageResponse<Transaction> transactions(
      long walletId, String type, LocalDate from, LocalDate to, int page, int size) {
    if (page < 0 || size < 1 || size > 100) throw new ApiException(ErrorCode.VALIDATION_ERROR);
    var fromAt = from == null ? null : DatabaseUtc.write(from.atStartOfDay(VIETNAM).toInstant());
    var toAt =
        to == null ? null : DatabaseUtc.write(to.plusDays(1).atStartOfDay(VIETNAM).toInstant());
    String where =
        """
        WHERE t.wallet_id = :wallet AND (:type IS NULL OR t.type = :type)
          AND (:from IS NULL OR t.created_at >= :from) AND (:to IS NULL OR t.created_at < :to)
        """;
    long total =
        db.sql("SELECT COUNT(*) FROM ledger_transactions t " + where)
            .param("wallet", walletId)
            .param("type", type)
            .param("from", fromAt)
            .param("to", toAt)
            .query(Long.class)
            .single();
    var items =
        db.sql(
                TRANSACTIONS
                    + where
                    + " GROUP BY t.id ORDER BY t.id DESC LIMIT :limit OFFSET :offset")
            .param("wallet", walletId)
            .param("type", type)
            .param("from", fromAt)
            .param("to", toAt)
            .param("limit", size)
            .param("offset", (long) page * size)
            .query(WalletService::transaction)
            .list();
    return new PageResponse<>(items, page, size, total, (int) ((total + size - 1) / size));
  }

  public Transaction transaction(long walletId, long id) {
    return db.sql(TRANSACTIONS + " WHERE t.wallet_id = :wallet AND t.id = :id GROUP BY t.id")
        .param("wallet", walletId)
        .param("id", id)
        .query(WalletService::transaction)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  public List<DebtBook.Debt> debts(long walletId) {
    return debts.list(walletId, false);
  }

  /** Income statistics of paid bookings in [from, to] (Vietnam dates); default: last 12 months. */
  public Earnings earnings(long walletId, LocalDate from, LocalDate to) {
    LocalDate today = LocalDate.now(clock.withZone(VIETNAM));
    LocalDate end = to == null ? today : to;
    LocalDate start = from == null ? end.minusMonths(11).withDayOfMonth(1) : from;
    if (start.isAfter(end) || start.isBefore(end.minusYears(3))) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("from", "Khoảng thời gian không hợp lệ."));
    }
    var fromAt = DatabaseUtc.write(start.atStartOfDay(VIETNAM).toInstant());
    var toAt = DatabaseUtc.write(end.plusDays(1).atStartOfDay(VIETNAM).toInstant());
    var months =
        db.sql(
                """
                SELECT DATE_FORMAT(CONVERT_TZ(i.paid_at, '+00:00', '+07:00'), '%Y-%m') AS month,
                  COUNT(*) AS jobs, SUM(i.total_amount) AS gross,
                  SUM(i.commission_amount - i.commission_reversed) AS commission,
                  SUM(CASE WHEN i.payment_method = 'VNPAY' THEN i.total_amount ELSE 0 END) AS online,
                  SUM(CASE WHEN i.payment_method = 'CASH' THEN i.total_amount ELSE 0 END) AS cash,
                  SUM(i.refunded_amount) AS refunded
                FROM booking_invoices i
                WHERE i.wallet_id = ? AND i.status = 'PAID' AND i.paid_at >= ? AND i.paid_at < ?
                GROUP BY month ORDER BY month
                """)
            .params(walletId, fromAt, toAt)
            .query((rs, n) -> {
              long gross = rs.getLong("gross");
              long commission = rs.getLong("commission");
              long refunded = rs.getLong("refunded");
              return new MonthIncome(
                  rs.getString("month"),
                  rs.getLong("jobs"),
                  gross,
                  commission,
                  gross - commission - refunded,
                  rs.getLong("online"),
                  rs.getLong("cash"),
                  refunded);
            })
            .list();
    long jobs = months.stream().mapToLong(MonthIncome::jobs).sum();
    long gross = months.stream().mapToLong(MonthIncome::gross).sum();
    long commission = months.stream().mapToLong(MonthIncome::commission).sum();
    long refunded = months.stream().mapToLong(MonthIncome::refunded).sum();
    var pendingSettled =
        db.sql(
                """
                SELECT COALESCE(SUM(CASE WHEN status IN ('PENDING','HELD') THEN remaining_amount END),0),
                  COALESCE(SUM(CASE WHEN status = 'SETTLED' THEN remaining_amount END),0)
                FROM worker_earnings WHERE wallet_id = ?
                """)
            .param(walletId)
            .query((rs, n) -> new long[] {rs.getLong(1), rs.getLong(2)})
            .single();
    var recent =
        db.sql(
                """
                SELECT i.booking_id, r.title, i.payment_method, i.total_amount,
                  i.commission_amount - i.commission_reversed AS commission, i.refunded_amount,
                  e.status AS earning_status, i.paid_at
                FROM booking_invoices i JOIN bookings b ON b.id = i.booking_id
                JOIN service_requests r ON r.id = b.service_request_id
                LEFT JOIN worker_earnings e ON e.invoice_id = i.id
                WHERE i.wallet_id = ? AND i.status = 'PAID' AND i.paid_at >= ? AND i.paid_at < ?
                ORDER BY i.paid_at DESC LIMIT 20
                """)
            .params(walletId, fromAt, toAt)
            .query((rs, n) -> {
              long total = rs.getLong("total_amount");
              long c = rs.getLong("commission");
              return new RecentJob(
                  rs.getLong("booking_id"),
                  rs.getString("title"),
                  rs.getString("payment_method"),
                  total,
                  c,
                  total - c - rs.getLong("refunded_amount"),
                  rs.getString("earning_status"),
                  DatabaseUtc.read(rs, "paid_at"));
            })
            .list();
    return new Earnings(
        start,
        end,
        jobs,
        gross,
        commission,
        gross - commission - refunded,
        months.stream().mapToLong(MonthIncome::online).sum(),
        months.stream().mapToLong(MonthIncome::cash).sum(),
        refunded,
        pendingSettled[0],
        pendingSettled[1],
        months,
        recent);
  }

  static final String TRANSACTIONS =
      """
      SELECT t.id, t.type, t.description, t.reason, t.booking_id, t.invoice_id, t.reference_type,
        t.reference_id, t.created_at, MAX(b.service_request_id) AS request_id, MAX(r.title) AS title,
        SUM(CASE WHEN p.account = 'WORKER_AVAILABLE' THEN p.credit - p.debit ELSE 0 END) AS d_available,
        SUM(CASE WHEN p.account = 'WORKER_PENDING' THEN p.credit - p.debit ELSE 0 END) AS d_pending,
        SUM(CASE WHEN p.account = 'WORKER_DEPOSIT' THEN p.credit - p.debit ELSE 0 END) AS d_deposit,
        SUM(CASE WHEN p.account = 'WORKER_LOCKED' THEN p.credit - p.debit ELSE 0 END) AS d_locked,
        SUM(CASE WHEN p.account = 'WORKER_DEBT' THEN p.debit - p.credit ELSE 0 END) AS d_debt
      FROM ledger_transactions t
      JOIN ledger_postings p ON p.transaction_id = t.id AND p.wallet_id = t.wallet_id
      LEFT JOIN bookings b ON b.id = t.booking_id
      LEFT JOIN service_requests r ON r.id = b.service_request_id
      """;

  static Transaction transaction(ResultSet rs, int row) throws SQLException {
    return new Transaction(
        rs.getLong("id"),
        rs.getString("type"),
        rs.getString("description"),
        rs.getString("reason"),
        rs.getObject("booking_id", Long.class),
        rs.getObject("request_id", Long.class),
        rs.getString("title"),
        rs.getObject("invoice_id", Long.class),
        rs.getString("reference_type"),
        rs.getObject("reference_id", Long.class),
        rs.getLong("d_available"),
        rs.getLong("d_pending"),
        rs.getLong("d_deposit"),
        rs.getLong("d_locked"),
        rs.getLong("d_debt"),
        DatabaseUtc.read(rs, "created_at"));
  }

  private long count(String sql, long walletId) {
    return db.sql(sql).param(walletId).query(Long.class).single();
  }

  public Wallet wallet(long profileId) {
    return wallets
        .findByProfile(profileId)
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }
}
