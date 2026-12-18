package com.homerepair.finance.payout;

import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.ledger.Ledger;
import com.homerepair.finance.ledger.LedgerAccount;
import com.homerepair.finance.payment.PaymentCompletion;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.wallet.DebtBook;
import com.homerepair.finance.wallet.WalletStore;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Moves pending online earnings to the available balance after the settlement period, when the
 * payment is verified, the booking is completed (or the paid inspection fee closed it) and no open
 * dispute affects the funds. Settled earnings repay outstanding debt first (oldest first).
 * Idempotent: each earning settles once (status check under lock plus the ledger key), and each
 * earning runs in its own transaction so one failure does not block the others.
 */
@Service
public class SettlementService {

  private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

  private final JdbcClient db;
  private final WalletStore wallets;
  private final DebtBook debts;
  private final Ledger ledger;
  private final FinanceNotifications notifications;
  private final TransactionTemplate tx;
  private final Clock clock;

  public SettlementService(
      JdbcClient db,
      WalletStore wallets,
      DebtBook debts,
      Ledger ledger,
      FinanceNotifications notifications,
      PlatformTransactionManager transactions,
      Clock clock) {
    this.db = db;
    this.wallets = wallets;
    this.debts = debts;
    this.ledger = ledger;
    this.notifications = notifications;
    this.tx = new TransactionTemplate(transactions);
    this.clock = clock;
  }

  /** Settles every due earning; returns how many were settled. */
  public int run() {
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var due =
        db.sql(
                """
                SELECT e.id FROM worker_earnings e
                JOIN booking_invoices i ON i.id = e.invoice_id
                JOIN bookings b ON b.id = e.booking_id
                WHERE e.status = 'PENDING' AND e.settle_after <= ? AND i.status = 'PAID'
                  AND b.payment_status = 'PAID' AND b.status IN ('COMPLETED', 'TERMINATED')
                  AND NOT EXISTS (SELECT 1 FROM payment_disputes d
                                  WHERE d.invoice_id = e.invoice_id AND d.status = 'OPEN')
                ORDER BY e.settle_after, e.id LIMIT 500
                """)
            .param(DatabaseUtc.write(now))
            .query(Long.class)
            .list();
    int settled = 0;
    for (long id : due) {
      try {
        if (Boolean.TRUE.equals(tx.execute(status -> settle(id, now)))) settled++;
      } catch (RuntimeException ex) {
        log.error("Settlement of earning {} failed", id, ex);
      }
    }
    return settled;
  }

  private boolean settle(long earningId, Instant now) {
    long walletId =
        db.sql("SELECT wallet_id FROM worker_earnings WHERE id = ?")
            .param(earningId)
            .query(Long.class)
            .single();
    wallets.lock(walletId);
    var row =
        db.sql(
                """
                SELECT e.remaining_amount, e.status, e.booking_id, e.invoice_id, e.settle_after
                FROM worker_earnings e WHERE e.id = ? FOR UPDATE
                """)
            .param(earningId)
            .query((rs, n) ->
                new Object[] {
                  rs.getLong(1),
                  rs.getString(2),
                  rs.getLong(3),
                  rs.getLong(4),
                  DatabaseUtc.read(rs, "settle_after")
                })
            .single();
    boolean openDispute =
        db.sql("SELECT COUNT(*) FROM payment_disputes WHERE invoice_id = ? AND status = 'OPEN'")
                .param(row[3])
                .query(Long.class)
                .single()
            > 0;
    if (!"PENDING".equals(row[1]) || ((Instant) row[4]).isAfter(now) || openDispute) {
      return false;
    }
    long amount = (long) row[0];
    if (amount > 0) {
      ledger.post(
          new Ledger.Entry("SETTLEMENT", "settle:" + earningId, "Đối soát thu nhập online")
              .wallet(walletId)
              .booking((Long) row[2])
              .invoice((Long) row[3])
              .reference("EARNING", earningId)
              .post(LedgerAccount.WORKER_PENDING, -amount)
              .post(LedgerAccount.WORKER_AVAILABLE, amount));
    }
    db.sql("UPDATE worker_earnings SET status = 'SETTLED', settled_at = ? WHERE id = ?")
        .params(DatabaseUtc.write(now), earningId)
        .update();
    var wallet = wallets.lock(walletId);
    long repaid =
        debts.repayFrom(
            wallet,
            LedgerAccount.WORKER_AVAILABLE,
            wallet.available(),
            "settle-repay:" + earningId,
            "Tự động trả công nợ từ thu nhập đã đối soát",
            now);
    notifications.wallet(
        walletId,
        null,
        "settled:" + earningId,
        repaid > 0
            ? "Đã đối soát %s ₫, trong đó %s ₫ dùng để trả công nợ"
                .formatted(PaymentCompletion.vnd(amount), PaymentCompletion.vnd(repaid))
            : "Đã đối soát %s ₫ vào số dư khả dụng".formatted(PaymentCompletion.vnd(amount)),
        FinanceNotifications.WALLET);
    return true;
  }
}
