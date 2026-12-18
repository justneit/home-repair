package com.homerepair.finance.payout;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.ledger.Ledger;
import com.homerepair.finance.ledger.LedgerAccount;
import com.homerepair.finance.payment.PaymentCompletion;
import com.homerepair.finance.policy.FinancePolicyService;
import com.homerepair.finance.support.FinanceActors.WorkerActor;
import com.homerepair.finance.support.FinanceAudit;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.wallet.FinanceEligibility;
import com.homerepair.finance.wallet.WalletStore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Simulated withdrawals. Requesting locks the amount (available → locked) atomically under the
 * wallet lock; only withdrawable funds (not pending earnings, deposits, held funds or funds needed
 * for debt and reservations) qualify. Rejection, cancellation and a confirmed failure release the
 * funds; an uncertain payout result keeps them locked until an administrator reconciles it. No real
 * bank transfer is ever made.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class WithdrawalService {

  public record Withdrawal(
      long id,
      long walletId,
      long amount,
      long fee,
      long netAmount,
      String status,
      String bankName,
      String accountNumberMasked,
      String accountNumber,
      String accountHolder,
      String payoutReference,
      String note,
      Instant requestedAt,
      Instant decidedAt,
      Instant processingAt,
      Instant completedAt,
      String workerName) {}

  /** What the administrator does next with a withdrawal. */
  public enum Decision {
    APPROVE,
    REJECT,
    PROCESS,
    PAID,
    FAILED,
    UNCERTAIN
  }

  private static final Set<String> CANCELLABLE = Set.of("REQUESTED", "APPROVED");

  private final JdbcClient db;
  private final WalletStore wallets;
  private final Ledger ledger;
  private final FinancePolicyService policies;
  private final FinanceEligibility eligibility;
  private final BankAccountService banks;
  private final FinanceAudit audit;
  private final FinanceNotifications notifications;
  private final Clock clock;

  public WithdrawalService(
      JdbcClient db,
      WalletStore wallets,
      Ledger ledger,
      FinancePolicyService policies,
      FinanceEligibility eligibility,
      BankAccountService banks,
      FinanceAudit audit,
      FinanceNotifications notifications,
      Clock clock) {
    this.db = db;
    this.wallets = wallets;
    this.ledger = ledger;
    this.policies = policies;
    this.eligibility = eligibility;
    this.banks = banks;
    this.audit = audit;
    this.notifications = notifications;
    this.clock = clock;
  }

  public Withdrawal request(WorkerActor worker, long amount, String idempotencyKey) {
    if (idempotencyKey == null || !idempotencyKey.matches("[A-Za-z0-9-]{8,64}")) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("idempotencyKey", "Thiếu mã yêu cầu hợp lệ."));
    }
    var policy = policies.current();
    if (amount < policy.minWithdrawal() || amount > 1_000_000_000L) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of(
              "amount",
              "Số tiền rút tối thiểu %s ₫."
                  .formatted(PaymentCompletion.vnd(policy.minWithdrawal()))));
    }
    var wallet = wallets.lockByProfile(worker.profileId());
    var existing = byKey(wallet.id(), idempotencyKey);
    if (existing.isPresent()) return existing.get();
    if (wallet.frozen()) throw new ApiException(ErrorCode.WALLET_FROZEN);
    var bank =
        banks
            .current(wallet.id(), true)
            .filter(b -> b.status().equals("VERIFIED"))
            .orElseThrow(() -> new ApiException(ErrorCode.BANK_ACCOUNT_NOT_VERIFIED));
    var standing = eligibility.standing(wallet, policy);
    if (standing.withdrawable() < amount) {
      throw new ApiException(
          ErrorCode.INSUFFICIENT_BALANCE,
          Map.of(
              "amount",
              "Bạn có thể rút tối đa %s ₫."
                  .formatted(PaymentCompletion.vnd(standing.withdrawable()))));
    }
    Instant now = now();
    long fee = policy.withdrawalFee();
    var key = new GeneratedKeyHolder();
    db.sql(
            """
            INSERT INTO withdrawal_requests
              (wallet_id, bank_account_id, amount, fee, net_amount, status, idempotency_key,
               bank_name, account_number, account_holder, requested_at, updated_at)
            VALUES (?,?,?,?,?,'REQUESTED',?,?,?,?,?,?)
            """)
        .params(
            wallet.id(),
            bank.id(),
            amount,
            fee,
            amount - fee,
            idempotencyKey,
            bank.bankName(),
            bank.accountNumber(),
            bank.accountHolder(),
            DatabaseUtc.write(now),
            DatabaseUtc.write(now))
        .update(key);
    long id = key.getKey().longValue();
    ledger.post(
        new Ledger.Entry("WITHDRAWAL_LOCK", "withdrawal-lock:" + id, "Khóa tiền cho yêu cầu rút")
            .wallet(wallet.id())
            .reference("WITHDRAWAL", id)
            .actor(worker.userId(), "WORKER")
            .post(LedgerAccount.WORKER_AVAILABLE, -amount)
            .post(LedgerAccount.WORKER_LOCKED, amount));
    notifications.admins(
        worker.userId(),
        "withdrawal:" + id + ":requested",
        "Có yêu cầu rút tiền mới",
        "/admin/finance/withdrawals");
    return get(id, false);
  }

  public Withdrawal cancel(WorkerActor worker, long id) {
    var wallet = wallets.lockByProfile(worker.profileId());
    var w = lock(id);
    if (w.walletId() != wallet.id()) throw new ApiException(ErrorCode.NOT_FOUND);
    if (!CANCELLABLE.contains(w.status()))
      throw new ApiException(ErrorCode.FINANCE_STATUS_CONFLICT);
    release(w, "CANCELLED", worker.userId(), "WORKER", null);
    return get(id, false);
  }

  public Withdrawal decide(long adminId, long id, Decision decision, String note) {
    var snapshot = get(id, true);
    wallets.lock(snapshot.walletId());
    var w = lock(id);
    String clean = note == null || note.isBlank() ? null : note.strip();
    boolean needsReason =
        decision == Decision.REJECT
            || decision == Decision.FAILED
            || decision == Decision.UNCERTAIN;
    if (needsReason && (clean == null || clean.length() < 5)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("note", "Nhập lý do (ít nhất 5 ký tự)."));
    }
    Instant now = now();
    switch (decision) {
      case APPROVE -> {
        require(w, "REQUESTED");
        update(id, "APPROVED", "decided_at", adminId, clean, now);
      }
      case REJECT -> {
        if (!CANCELLABLE.contains(w.status())) throw conflict();
        release(w, "REJECTED", adminId, "ADMIN", clean);
      }
      case PROCESS -> {
        require(w, "APPROVED");
        update(id, "PROCESSING", "processing_at", adminId, clean, now);
      }
      case PAID -> {
        if (!w.status().equals("PROCESSING") && !w.status().equals("UNCERTAIN")) throw conflict();
        ledger.post(
            new Ledger.Entry(
                    "WITHDRAWAL_PAYOUT",
                    "withdrawal-paid:" + id,
                    "Chi trả rút tiền (mô phỏng) tới "
                        + w.bankName()
                        + " "
                        + w.accountNumberMasked())
                .wallet(w.walletId())
                .reference("WITHDRAWAL", id)
                .actor(adminId, "ADMIN")
                .reason(clean)
                .post(LedgerAccount.WORKER_LOCKED, -w.amount())
                .post(LedgerAccount.PROVIDER_CLEARING, -w.netAmount())
                .post(LedgerAccount.PLATFORM_FEES, w.fee()));
        db.sql(
                """
                UPDATE withdrawal_requests SET status = 'PAID', payout_reference = ?,
                  completed_at = ?, note = COALESCE(?, note), updated_at = ? WHERE id = ?
                """)
            .params("SIM-" + id, DatabaseUtc.write(now), clean, DatabaseUtc.write(now), id)
            .update();
      }
      case FAILED -> {
        if (!w.status().equals("PROCESSING") && !w.status().equals("UNCERTAIN")) throw conflict();
        release(w, "FAILED", adminId, "ADMIN", clean);
      }
      case UNCERTAIN -> {
        require(w, "PROCESSING");
        update(id, "UNCERTAIN", null, adminId, clean, now);
      }
    }
    audit.admin(
        adminId,
        "WITHDRAWAL_" + decision.name(),
        "WITHDRAWAL",
        id,
        clean,
        "amount=" + w.amount() + ", from=" + w.status());
    String title =
        switch (decision) {
          case APPROVE -> "Yêu cầu rút tiền đã được duyệt";
          case REJECT -> "Yêu cầu rút tiền bị từ chối, tiền đã được mở khóa";
          case PROCESS -> "Yêu cầu rút tiền đang được xử lý";
          case PAID -> "Đã chi trả yêu cầu rút tiền (mô phỏng)";
          case FAILED -> "Chi trả thất bại, tiền đã được mở khóa";
          case UNCERTAIN -> "Kết quả chi trả đang được đối soát";
        };
    notifications.wallet(
        w.walletId(),
        adminId,
        "withdrawal:" + id + ":" + decision.name().toLowerCase(),
        title,
        FinanceNotifications.WALLET);
    return get(id, true);
  }

  private void release(Withdrawal w, String status, long actor, String role, String note) {
    Instant now = now();
    ledger.post(
        new Ledger.Entry("WITHDRAWAL_RELEASE", "withdrawal-release:" + w.id(), "Mở khóa tiền rút")
            .wallet(w.walletId())
            .reference("WITHDRAWAL", w.id())
            .actor(actor, role)
            .reason(note)
            .post(LedgerAccount.WORKER_LOCKED, -w.amount())
            .post(LedgerAccount.WORKER_AVAILABLE, w.amount()));
    db.sql(
            """
            UPDATE withdrawal_requests SET status = ?, note = COALESCE(?, note), decided_at = ?,
              decided_by_id = CASE WHEN ? = 'ADMIN' THEN ? ELSE decided_by_id END,
              completed_at = ?, updated_at = ? WHERE id = ?
            """)
        .params(
            status,
            note,
            DatabaseUtc.write(now),
            role,
            actor,
            DatabaseUtc.write(now),
            DatabaseUtc.write(now),
            w.id())
        .update();
  }

  private void update(
      long id, String status, String timeColumn, long adminId, String note, Instant now) {
    db.sql(
            ("UPDATE withdrawal_requests SET status = ?, decided_by_id = ?, note = COALESCE(?, note),"
                + (timeColumn == null ? "" : " " + timeColumn + " = ?,")
                + " updated_at = ? WHERE id = ?"))
        .params(
            timeColumn == null
                ? new Object[] {status, adminId, note, DatabaseUtc.write(now), id}
                : new Object[] {
                  status, adminId, note, DatabaseUtc.write(now), DatabaseUtc.write(now), id
                })
        .update();
  }

  private static void require(Withdrawal w, String status) {
    if (!w.status().equals(status)) throw conflict();
  }

  private static ApiException conflict() {
    return new ApiException(ErrorCode.FINANCE_STATUS_CONFLICT);
  }

  @Transactional(readOnly = true)
  public List<Withdrawal> forWallet(long walletId) {
    return db.sql(SELECT + " WHERE r.wallet_id = ? ORDER BY r.id DESC LIMIT 100")
        .param(walletId)
        .query((rs, row) -> map(rs, false))
        .list();
  }

  @Transactional(readOnly = true)
  public List<Withdrawal> list(String status) {
    return db.sql(SELECT + " WHERE (? IS NULL OR r.status = ?) ORDER BY r.id DESC LIMIT 200")
        .params(status, status)
        .query((rs, row) -> map(rs, true))
        .list();
  }

  public Withdrawal get(long id, boolean reveal) {
    return db.sql(SELECT + " WHERE r.id = ?")
        .param(id)
        .query((rs, row) -> map(rs, reveal))
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private Withdrawal lock(long id) {
    return db.sql(
            """
            SELECT r.*, NULL AS full_name FROM withdrawal_requests r WHERE r.id = ? FOR UPDATE
            """)
        .param(id)
        .query((rs, row) -> map(rs, true))
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private Optional<Withdrawal> byKey(long walletId, String key) {
    return db.sql(SELECT + " WHERE r.wallet_id = ? AND r.idempotency_key = ?")
        .params(walletId, key)
        .query((rs, row) -> map(rs, false))
        .optional();
  }

  private static final String SELECT =
      """
      SELECT r.*, u.full_name FROM withdrawal_requests r
      JOIN worker_wallets w ON w.id = r.wallet_id
      JOIN worker_profiles p ON p.id = w.worker_profile_id
      JOIN users u ON u.id = p.user_id
      """;

  private static Withdrawal map(ResultSet rs, boolean reveal) throws SQLException {
    String number = rs.getString("account_number");
    return new Withdrawal(
        rs.getLong("id"),
        rs.getLong("wallet_id"),
        rs.getLong("amount"),
        rs.getLong("fee"),
        rs.getLong("net_amount"),
        rs.getString("status"),
        rs.getString("bank_name"),
        BankAccountService.mask(number),
        reveal ? number : null,
        rs.getString("account_holder"),
        rs.getString("payout_reference"),
        rs.getString("note"),
        DatabaseUtc.read(rs, "requested_at"),
        DatabaseUtc.read(rs, "decided_at"),
        DatabaseUtc.read(rs, "processing_at"),
        DatabaseUtc.read(rs, "completed_at"),
        rs.getString("full_name"));
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
