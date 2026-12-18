package com.homerepair.finance.payment;

import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.wallet.WalletStore;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Commission reservations: estimated obligations of active bookings, used only to compute the
 * worker's financial capacity. They are never deductions or revenue. Callers hold the wallet lock.
 */
@Component
public class Reservations {

  public record Reservation(
      long id, long bookingId, long walletId, long policyId, long amount, String status) {}

  private final JdbcClient db;
  private final WalletStore wallets;

  public Reservations(JdbcClient db, WalletStore wallets) {
    this.db = db;
    this.wallets = wallets;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void create(long bookingId, long walletId, long policyId, long amount, Instant now) {
    db.sql(
            """
            INSERT INTO commission_reservations
              (booking_id, wallet_id, policy_id, amount, status, created_at, updated_at)
            VALUES (?,?,?,?,'ACTIVE',?,?)
            """)
        .params(
            bookingId, walletId, policyId, amount, DatabaseUtc.write(now), DatabaseUtc.write(now))
        .update();
    wallets.addReserved(walletId, amount);
  }

  public Optional<Reservation> find(long bookingId) {
    return db.sql("SELECT * FROM commission_reservations WHERE booking_id = ?")
        .param(bookingId)
        .query((rs, row) ->
            new Reservation(
                rs.getLong("id"),
                rs.getLong("booking_id"),
                rs.getLong("wallet_id"),
                rs.getLong("policy_id"),
                rs.getLong("amount"),
                rs.getString("status")))
        .optional();
  }

  /** Changes an active reservation to {@code amount} (price adjustment or final invoice). */
  @Transactional(propagation = Propagation.MANDATORY)
  public void update(long bookingId, long amount, Instant now) {
    find(bookingId)
        .filter(r -> r.status().equals("ACTIVE") && r.amount() != amount)
        .ifPresent(r -> {
          wallets.lock(r.walletId());
          db.sql("UPDATE commission_reservations SET amount = ?, updated_at = ? WHERE id = ?")
              .params(amount, DatabaseUtc.write(now), r.id())
              .update();
          wallets.addReserved(r.walletId(), amount - r.amount());
        });
  }

  /** Ends an active reservation: CONSUMED when settled, RELEASED when cancelled or waived. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void close(long bookingId, String status, Instant now) {
    find(bookingId)
        .filter(r -> r.status().equals("ACTIVE"))
        .ifPresent(r -> {
          wallets.lock(r.walletId());
          db.sql("UPDATE commission_reservations SET status = ?, updated_at = ? WHERE id = ?")
              .params(status, DatabaseUtc.write(now), r.id())
              .update();
          wallets.addReserved(r.walletId(), -r.amount());
        });
  }
}
