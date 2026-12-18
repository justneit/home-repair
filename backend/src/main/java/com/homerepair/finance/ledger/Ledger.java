package com.homerepair.finance.ledger;

import com.homerepair.common.persistence.DatabaseUtc;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The authoritative, append-only financial ledger. Every movement is one journal entry whose debits
 * equal its credits; the wallet columns of the affected worker accounts are updated in the same
 * statement sequence, so ledger and cached balances stay consistent. An idempotency key makes each
 * business movement apply at most once. Nothing is ever updated or deleted here.
 *
 * <p>Callers must hold the wallet row lock before posting to wallet accounts.
 */
@Component
public class Ledger {

  /** A change of one account's natural balance (positive = the balance grows). */
  public record Posting(LedgerAccount account, Long walletId, long change) {
    public static Posting wallet(LedgerAccount account, long walletId, long change) {
      if (!account.isWalletAccount()) throw new IllegalArgumentException(account.name());
      return new Posting(account, walletId, change);
    }

    public static Posting platform(LedgerAccount account, long change) {
      if (account.isWalletAccount()) throw new IllegalArgumentException(account.name());
      return new Posting(account, null, change);
    }

    long signedDebit() {
      return account.debitNormal() ? change : -change;
    }
  }

  /** One journal entry. */
  public static final class Entry {
    private final String type;
    private final String key;
    private final String description;
    private Long walletId;
    private Long bookingId;
    private Long invoiceId;
    private String referenceType;
    private Long referenceId;
    private String reason;
    private Long actorId;
    private String actorRole = "SYSTEM";
    private final List<Posting> postings = new ArrayList<>();

    public Entry(String type, String key, String description) {
      this.type = type;
      this.key = key;
      this.description = description;
    }

    public Entry wallet(long id) {
      walletId = id;
      return this;
    }

    public Entry booking(Long id) {
      bookingId = id;
      return this;
    }

    public Entry invoice(Long id) {
      invoiceId = id;
      return this;
    }

    public Entry reference(String type, Long id) {
      referenceType = type;
      referenceId = id;
      return this;
    }

    public Entry reason(String text) {
      reason = text;
      return this;
    }

    public Entry actor(Long id, String role) {
      actorId = id;
      actorRole = role;
      return this;
    }

    public Entry post(LedgerAccount account, long change) {
      if (change != 0) {
        postings.add(
            account.isWalletAccount()
                ? Posting.wallet(account, requireWallet(), change)
                : Posting.platform(account, change));
      }
      return this;
    }

    private long requireWallet() {
      if (walletId == null) throw new IllegalStateException("Entry has no wallet");
      return walletId;
    }

    public List<Posting> postings() {
      return List.copyOf(postings);
    }
  }

  private final JdbcClient db;
  private final Clock clock;

  public Ledger(JdbcClient db, Clock clock) {
    this.db = db;
    this.clock = clock;
  }

  /** Whether a movement with this key was already recorded. */
  @Transactional(propagation = Propagation.MANDATORY)
  public boolean exists(String key) {
    return db.sql("SELECT COUNT(*) FROM ledger_transactions WHERE idempotency_key = ?")
            .param(key)
            .query(Long.class)
            .single()
        > 0;
  }

  /**
   * Records the entry and updates the cached wallet balances. Returns the journal id, or empty if
   * the key was already recorded (nothing is applied twice). The database rejects negative wallet
   * balances (check constraint), which rolls the whole transaction back.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public Optional<Long> post(Entry entry) {
    if (exists(entry.key)) {
      return Optional.empty();
    }
    long balance = entry.postings.stream().mapToLong(Posting::signedDebit).sum();
    if (balance != 0) {
      throw new IllegalStateException("Unbalanced ledger entry " + entry.key + ": " + balance);
    }
    if (entry.postings.isEmpty()) {
      return Optional.empty(); // nothing moves (e.g. a zero commission)
    }
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var keyHolder = new org.springframework.jdbc.support.GeneratedKeyHolder();
    db.sql(
            """
            INSERT INTO ledger_transactions
              (type, idempotency_key, wallet_id, booking_id, invoice_id, reference_type,
               reference_id, description, reason, actor_id, actor_role, created_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
            """)
        .params(
            entry.type,
            entry.key,
            entry.walletId,
            entry.bookingId,
            entry.invoiceId,
            entry.referenceType,
            entry.referenceId,
            entry.description,
            entry.reason,
            entry.actorId,
            entry.actorRole,
            DatabaseUtc.write(now))
        .update(keyHolder);
    long id = keyHolder.getKey().longValue();
    for (Posting posting : entry.postings) {
      long debit = Math.max(posting.signedDebit(), 0);
      long credit = Math.max(-posting.signedDebit(), 0);
      db.sql(
              """
              INSERT INTO ledger_postings (transaction_id, account, wallet_id, debit, credit)
              VALUES (?,?,?,?,?)
              """)
          .params(id, posting.account().name(), posting.walletId(), debit, credit)
          .update();
      if (posting.account().isWalletAccount()) {
        String column = posting.account().walletColumn();
        db.sql(
                "UPDATE worker_wallets SET %s = %s + ?, updated_at = ? WHERE id = ?"
                    .formatted(column, column))
            .params(posting.change(), DatabaseUtc.write(now), posting.walletId())
            .update();
      }
    }
    return Optional.of(id);
  }
}
