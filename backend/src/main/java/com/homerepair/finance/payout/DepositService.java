package com.homerepair.finance.payout;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.ledger.Ledger;
import com.homerepair.finance.ledger.LedgerAccount;
import com.homerepair.finance.payment.PaymentCompletion;
import com.homerepair.finance.payment.PaymentTxn;
import com.homerepair.finance.payment.PaymentTxnStore;
import com.homerepair.finance.payment.ProviderResult;
import com.homerepair.finance.policy.FinancePolicyService;
import com.homerepair.finance.support.FinanceActors.WorkerActor;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.vnpay.PaymentGateway;
import com.homerepair.finance.wallet.DebtBook;
import com.homerepair.finance.wallet.WalletStore;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Worker deposits through VNPay. Funds are credited only after a verified payment; outstanding debt
 * is repaid first (oldest first) and the rest goes to the deposit balance. A deposit is credited at
 * most once (ledger idempotency key and the attempt status).
 */
@Service
public class DepositService {

  public record Deposit(
      long id,
      long amount,
      String status,
      long appliedToDebt,
      long creditedToDeposit,
      Instant createdAt,
      Instant completedAt,
      String txnRef,
      String paymentUrl,
      String providerMode) {}

  public record Started(
      long depositId, String txnRef, String paymentUrl, String mode, Instant expiresAt) {}

  private final JdbcClient db;
  private final WalletStore wallets;
  private final DebtBook debts;
  private final Ledger ledger;
  private final FinancePolicyService policies;
  private final PaymentTxnStore txns;
  private final PaymentGateway gateway;
  private final FinanceNotifications notifications;
  private final com.homerepair.finance.vnpay.VnpayProperties vnpay;
  private final Clock clock;

  public DepositService(
      JdbcClient db,
      WalletStore wallets,
      DebtBook debts,
      Ledger ledger,
      FinancePolicyService policies,
      PaymentTxnStore txns,
      PaymentGateway gateway,
      FinanceNotifications notifications,
      com.homerepair.finance.vnpay.VnpayProperties vnpay,
      Clock clock) {
    this.db = db;
    this.wallets = wallets;
    this.debts = debts;
    this.ledger = ledger;
    this.policies = policies;
    this.txns = txns;
    this.gateway = gateway;
    this.notifications = notifications;
    this.vnpay = vnpay;
    this.clock = clock;
  }

  @Transactional
  public Started start(WorkerActor worker, long amount, String clientIp) {
    var policy = policies.current();
    if (amount < policy.minDeposit() || amount > 50_000_000) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of(
              "amount",
              "Số tiền nạp từ %s ₫ đến 50.000.000 ₫."
                  .formatted(PaymentCompletion.vnd(policy.minDeposit()))));
    }
    var wallet = wallets.lockByProfile(worker.profileId());
    Instant now = now();
    var key = new GeneratedKeyHolder();
    db.sql(
            """
            INSERT INTO wallet_deposits (wallet_id, amount, status, created_at)
            VALUES (?,?,'PENDING',?)
            """)
        .params(wallet.id(), amount, DatabaseUtc.write(now))
        .update(key);
    long depositId = key.getKey().longValue();
    String ref = PaymentTxnStore.newReference("HVD");
    Instant expires = now.plus(vnpay.expiry());
    String createDate = PaymentGateway.date(now);
    long txnId =
        txns.insert(
            "DEPOSIT",
            null,
            depositId,
            worker.userId(),
            gateway.mode(),
            ref,
            amount,
            createDate,
            clientIp,
            expires,
            now);
    var txn = txns.get(txnId);
    String url =
        gateway.paymentUrl(
            new PaymentGateway.PayRequest(
                ref, amount, txn.orderInfo(), createDate, PaymentGateway.date(expires), clientIp));
    txns.setUrl(txnId, url);
    return new Started(depositId, ref, url, gateway.mode(), expires);
  }

  /** Applies a verified provider result to a deposit attempt. Returns false if already final. */
  @Transactional(propagation = Propagation.MANDATORY)
  public boolean apply(PaymentTxn txn, ProviderResult result, String source) {
    long walletId =
        db.sql("SELECT wallet_id FROM wallet_deposits WHERE id = ?")
            .param(txn.depositId())
            .query(Long.class)
            .single();
    var wallet = wallets.lock(walletId);
    var current = txns.lock(txn.id());
    if (!current.pending() && !"EXPIRED".equals(current.status())) {
      return false;
    }
    Instant now = now();
    if (!result.success()) {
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
      db.sql("UPDATE wallet_deposits SET status = 'FAILED', completed_at = ? WHERE id = ?")
          .params(DatabaseUtc.write(now), txn.depositId())
          .update();
      notifications.wallet(
          walletId,
          null,
          "deposit:" + txn.depositId() + ":failed",
          "Nạp tiền không thành công",
          FinanceNotifications.WALLET);
      return true;
    }
    long amount = current.amount();
    long repay = Math.min(wallet.debt(), amount);
    txns.result(
        current.id(),
        "SUCCEEDED",
        result.providerTxnNo(),
        result.bankCode(),
        result.responseCode(),
        result.transactionStatus(),
        result.payDate(),
        0,
        source,
        null,
        now);
    ledger.post(
        new Ledger.Entry("DEPOSIT", "deposit:" + txn.depositId(), "Nạp tiền vào ví qua VNPay")
            .wallet(walletId)
            .reference("DEPOSIT", txn.depositId())
            .post(LedgerAccount.PROVIDER_CLEARING, amount)
            .post(LedgerAccount.WORKER_DEBT, -repay)
            .post(LedgerAccount.WORKER_DEPOSIT, amount - repay));
    if (repay > 0) debts.allocate(walletId, repay, now);
    db.sql(
            """
            UPDATE wallet_deposits SET status = 'SUCCEEDED', applied_to_debt = ?,
              credited_to_deposit = ?, completed_at = ? WHERE id = ?
            """)
        .params(repay, amount - repay, DatabaseUtc.write(now), txn.depositId())
        .update();
    notifications.wallet(
        walletId,
        null,
        "deposit:" + txn.depositId() + ":succeeded",
        repay > 0
            ? "Nạp %s ₫ thành công, đã trả %s ₫ công nợ"
                .formatted(PaymentCompletion.vnd(amount), PaymentCompletion.vnd(repay))
            : "Nạp %s ₫ vào ví thành công".formatted(PaymentCompletion.vnd(amount)),
        FinanceNotifications.WALLET);
    return true;
  }

  /** The provider has no record of a payment and the link expired. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void expire(PaymentTxn txn) {
    long walletId =
        db.sql("SELECT wallet_id FROM wallet_deposits WHERE id = ?")
            .param(txn.depositId())
            .query(Long.class)
            .single();
    wallets.lock(walletId);
    var current = txns.lock(txn.id());
    if (!current.pending()) return;
    Instant now = now();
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
    db.sql(
            "UPDATE wallet_deposits SET status = 'EXPIRED', completed_at = ? WHERE id = ? AND status = 'PENDING'")
        .params(DatabaseUtc.write(now), txn.depositId())
        .update();
  }

  @Transactional(readOnly = true)
  public List<Deposit> list(long walletId) {
    return db.sql(
            """
            SELECT d.*, t.txn_ref, t.payment_url, t.provider_mode, t.status AS txn_status,
              t.expires_at
            FROM wallet_deposits d LEFT JOIN payment_transactions t ON t.deposit_id = d.id
            WHERE d.wallet_id = ? ORDER BY d.id DESC LIMIT 50
            """)
        .param(walletId)
        .query((rs, row) -> {
          Instant expires = DatabaseUtc.read(rs, "expires_at");
          boolean open =
              "PENDING".equals(rs.getString("status"))
                  && expires != null
                  && expires.isAfter(clock.instant());
          return new Deposit(
              rs.getLong("id"),
              rs.getLong("amount"),
              rs.getString("status"),
              rs.getLong("applied_to_debt"),
              rs.getLong("credited_to_deposit"),
              DatabaseUtc.read(rs, "created_at"),
              DatabaseUtc.read(rs, "completed_at"),
              rs.getString("txn_ref"),
              open ? rs.getString("payment_url") : null,
              rs.getString("provider_mode"));
        })
        .list();
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
