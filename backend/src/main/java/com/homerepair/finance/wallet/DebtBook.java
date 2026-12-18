package com.homerepair.finance.wallet;

import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.ledger.Ledger;
import com.homerepair.finance.ledger.LedgerAccount;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Debt rows behind the {@code WORKER_DEBT} account. The sum of outstanding amounts always equals
 * the wallet's debt balance: callers post the ledger movement and update the rows together.
 */
@Component
public class DebtBook {

  public record Debt(
      long id,
      String kind,
      Long bookingId,
      Long invoiceId,
      long originalAmount,
      long outstandingAmount,
      String status,
      Instant dueAt,
      Instant createdAt,
      Instant settledAt) {}

  private final JdbcClient db;
  private final Ledger ledger;

  public DebtBook(JdbcClient db, Ledger ledger) {
    this.db = db;
    this.ledger = ledger;
  }

  /** Records a new debt row (the caller posts the matching WORKER_DEBT increase). */
  @Transactional(propagation = Propagation.MANDATORY)
  public void open(
      long walletId,
      String kind,
      Long bookingId,
      Long invoiceId,
      long amount,
      Instant now,
      Instant due) {
    if (amount <= 0) return;
    db.sql(
            """
            INSERT INTO worker_debts
              (wallet_id, kind, booking_id, invoice_id, original_amount, outstanding_amount, status,
               due_at, created_at)
            VALUES (?,?,?,?,?,?,'OPEN',?,?)
            """)
        .params(
            walletId,
            kind,
            bookingId,
            invoiceId,
            amount,
            amount,
            DatabaseUtc.write(due),
            DatabaseUtc.write(now))
        .update();
  }

  /** Reduces open debts oldest-first by {@code amount} (the caller posts the ledger movement). */
  @Transactional(propagation = Propagation.MANDATORY)
  public void allocate(long walletId, long amount, Instant now) {
    long left = amount;
    var open =
        db.sql(
                """
                SELECT id, outstanding_amount FROM worker_debts
                WHERE wallet_id = ? AND status = 'OPEN' ORDER BY due_at, id FOR UPDATE
                """)
            .param(walletId)
            .query((rs, row) -> new long[] {rs.getLong(1), rs.getLong(2)})
            .list();
    for (long[] debt : open) {
      if (left <= 0) break;
      long paid = Math.min(left, debt[1]);
      left -= paid;
      boolean settled = paid == debt[1];
      db.sql(
              """
              UPDATE worker_debts SET outstanding_amount = outstanding_amount - ?,
                status = ?, settled_at = ? WHERE id = ?
              """)
          .params(
              paid, settled ? "SETTLED" : "OPEN", settled ? DatabaseUtc.write(now) : null, debt[0])
          .update();
    }
    if (left > 0) {
      throw new IllegalStateException("Debt rows do not cover the repayment of wallet " + walletId);
    }
  }

  /**
   * Repays as much debt as possible from {@code source} (a credit-normal worker account holding at
   * least {@code available}). Returns the amount repaid.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public long repayFrom(
      Wallet wallet,
      LedgerAccount source,
      long available,
      String key,
      String description,
      Instant now) {
    long repay = Math.min(wallet.debt(), available);
    if (repay <= 0) return 0;
    ledger.post(
        new Ledger.Entry("DEBT_REPAYMENT", key, description)
            .wallet(wallet.id())
            .post(source, -repay)
            .post(LedgerAccount.WORKER_DEBT, -repay));
    allocate(wallet.id(), repay, now);
    return repay;
  }

  public List<Debt> list(long walletId, boolean openOnly) {
    return db.sql(
            """
            SELECT * FROM worker_debts WHERE wallet_id = ? AND (? = FALSE OR status = 'OPEN')
            ORDER BY status = 'OPEN' DESC, due_at, id LIMIT 200
            """)
        .params(walletId, openOnly)
        .query((rs, row) ->
            new Debt(
                rs.getLong("id"),
                rs.getString("kind"),
                rs.getObject("booking_id", Long.class),
                rs.getObject("invoice_id", Long.class),
                rs.getLong("original_amount"),
                rs.getLong("outstanding_amount"),
                rs.getString("status"),
                DatabaseUtc.read(rs, "due_at"),
                DatabaseUtc.read(rs, "created_at"),
                DatabaseUtc.read(rs, "settled_at")))
        .list();
  }

  /** Outstanding amount past its due date. */
  public long overdue(long walletId, Instant now) {
    return db.sql(
            """
            SELECT COALESCE(SUM(outstanding_amount), 0) FROM worker_debts
            WHERE wallet_id = ? AND status = 'OPEN' AND due_at < ?
            """)
        .params(walletId, DatabaseUtc.write(now))
        .query(Long.class)
        .single();
  }

  public Instant nextDue(long walletId) {
    return db.sql(
            """
            SELECT due_at FROM worker_debts WHERE wallet_id = ? AND status = 'OPEN'
            ORDER BY due_at LIMIT 1
            """)
        .param(walletId)
        .query((rs, row) -> DatabaseUtc.read(rs, "due_at"))
        .optional()
        .orElse(null);
  }
}
