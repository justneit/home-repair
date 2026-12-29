package com.homerepair.finance.wallet;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Wallet rows. Balances are never written here directly; they change only through {@code
 * Ledger.post} (and the reservation counter, which is not money).
 */
@Component
public class WalletStore {

  private final JdbcClient db;
  private final Clock clock;

  public WalletStore(JdbcClient db, Clock clock) {
    this.db = db;
    this.clock = clock;
  }

  /** Creates the worker's wallet with zero balances if it does not exist yet. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void ensure(long profileId) {
    var now = DatabaseUtc.write(clock.instant());
    db.sql(
            """
            INSERT INTO worker_wallets (worker_profile_id, created_at, updated_at) VALUES (?,?,?)
            ON DUPLICATE KEY UPDATE id = id
            """)
        .params(profileId, now, now)
        .update();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Wallet lockByProfile(long profileId) {
    ensure(profileId);
    return db.sql("SELECT * FROM worker_wallets WHERE worker_profile_id = ? FOR UPDATE")
        .param(profileId)
        .query(WalletStore::map)
        .single();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Wallet lock(long walletId) {
    return db.sql("SELECT * FROM worker_wallets WHERE id = ? FOR UPDATE")
        .param(walletId)
        .query(WalletStore::map)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  public Wallet get(long walletId) {
    return db.sql("SELECT * FROM worker_wallets WHERE id = ?")
        .param(walletId)
        .query(WalletStore::map)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  public Optional<Wallet> findByProfile(long profileId) {
    return db.sql("SELECT * FROM worker_wallets WHERE worker_profile_id = ?")
        .param(profileId)
        .query(WalletStore::map)
        .optional();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void addReserved(long walletId, long delta) {
    if (delta == 0) return;
    db.sql(
            """
            UPDATE worker_wallets SET reserved_commission = reserved_commission + ?, updated_at = ?
            WHERE id = ?
            """)
        .params(delta, DatabaseUtc.write(clock.instant()), walletId)
        .update();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void setStatus(long walletId, String status, String reason) {
    db.sql("UPDATE worker_wallets SET status = ?, status_reason = ?, updated_at = ? WHERE id = ?")
        .params(status, reason, DatabaseUtc.write(clock.instant()), walletId)
        .update();
  }

  public static Wallet map(ResultSet rs, int row) throws SQLException {
    return new Wallet(
        rs.getLong("id"),
        rs.getLong("worker_profile_id"),
        rs.getLong("available_balance"),
        rs.getLong("pending_balance"),
        rs.getLong("deposit_balance"),
        rs.getLong("locked_balance"),
        rs.getLong("debt_balance"),
        rs.getLong("reserved_commission"),
        rs.getString("status"),
        rs.getString("status_reason"),
        DatabaseUtc.read(rs, "created_at"));
  }
}
