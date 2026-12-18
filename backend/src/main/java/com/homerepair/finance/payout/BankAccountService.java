package com.homerepair.finance.payout;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.support.FinanceAudit;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.wallet.WalletStore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Payout bank accounts. A new or changed account needs admin verification before withdrawals; the
 * previous account is kept as REPLACED. Account numbers are masked except for administrators
 * verifying them or processing a payout.
 */
@Service
@Transactional
public class BankAccountService {

  public record BankAccount(
      long id,
      long walletId,
      String bankName,
      String accountNumberMasked,
      String accountNumber,
      String accountHolder,
      String status,
      String reviewNote,
      Instant reviewedAt,
      Instant createdAt,
      String workerName) {}

  public record Form(String bankName, String accountNumber, String accountHolder) {}

  private final JdbcClient db;
  private final WalletStore wallets;
  private final FinanceAudit audit;
  private final FinanceNotifications notifications;
  private final Clock clock;

  public BankAccountService(
      JdbcClient db,
      WalletStore wallets,
      FinanceAudit audit,
      FinanceNotifications notifications,
      Clock clock) {
    this.db = db;
    this.wallets = wallets;
    this.audit = audit;
    this.notifications = notifications;
    this.clock = clock;
  }

  public static String mask(String number) {
    if (number == null) return null;
    return number.length() <= 4 ? "••••" : "•••• " + number.substring(number.length() - 4);
  }

  @Transactional(readOnly = true)
  public Optional<BankAccount> current(long walletId, boolean reveal) {
    return db.sql(SELECT + " WHERE a.wallet_id = ? AND a.status <> 'REPLACED'")
        .param(walletId)
        .query((rs, row) -> map(rs, reveal))
        .optional();
  }

  public BankAccount save(long profileId, long userId, Form form) {
    var errors = new LinkedHashMap<String, String>();
    String bank = form.bankName() == null ? "" : form.bankName().strip();
    String number = form.accountNumber() == null ? "" : form.accountNumber().replaceAll("\\s", "");
    String holder = form.accountHolder() == null ? "" : form.accountHolder().strip();
    if (bank.length() < 2 || bank.length() > 100) errors.put("bankName", "Nhập tên ngân hàng.");
    if (!number.matches("\\d{6,20}")) errors.put("accountNumber", "Số tài khoản gồm 6–20 chữ số.");
    if (holder.length() < 2 || holder.length() > 100) {
      errors.put("accountHolder", "Nhập tên chủ tài khoản.");
    }
    if (!errors.isEmpty()) throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.copyOf(errors));
    var wallet = wallets.lockByProfile(profileId);
    Instant now = clock.instant();
    var existing = current(wallet.id(), true);
    if (existing.isPresent()) {
      var a = existing.get();
      if (a.bankName().equals(bank)
          && a.accountNumber().equals(number)
          && a.accountHolder().equalsIgnoreCase(holder)
          && !a.status().equals("REJECTED")) {
        return current(wallet.id(), false).orElseThrow();
      }
      db.sql("UPDATE worker_bank_accounts SET status = 'REPLACED' WHERE id = ?")
          .param(a.id())
          .update();
    }
    db.sql(
            """
            INSERT INTO worker_bank_accounts
              (wallet_id, bank_name, account_number, account_holder, status, created_at)
            VALUES (?,?,?,?,'PENDING',?)
            """)
        .params(
            wallet.id(),
            bank,
            number,
            holder.toUpperCase(java.util.Locale.ROOT),
            DatabaseUtc.write(now))
        .update();
    audit.record(
        userId,
        "WORKER",
        "BANK_ACCOUNT_SUBMITTED",
        "WALLET",
        wallet.id(),
        null,
        bank + " " + mask(number));
    notifications.admins(
        userId,
        "bank-account:" + wallet.id() + ":" + now.toEpochMilli(),
        "Có tài khoản ngân hàng cần xác minh",
        "/admin/finance/withdrawals");
    return current(wallet.id(), false).orElseThrow();
  }

  public BankAccount review(long adminId, long accountId, boolean approve, String note) {
    if (!approve && (note == null || note.strip().length() < 5)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("note", "Nhập lý do từ chối (ít nhất 5 ký tự)."));
    }
    var account =
        db.sql(SELECT + " WHERE a.id = ? FOR UPDATE")
            .param(accountId)
            .query((rs, row) -> map(rs, true))
            .optional()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    if (!account.status().equals("PENDING")) {
      throw new ApiException(ErrorCode.FINANCE_STATUS_CONFLICT);
    }
    Instant now = clock.instant();
    db.sql(
            """
            UPDATE worker_bank_accounts SET status = ?, review_note = ?, reviewed_by_id = ?,
              reviewed_at = ? WHERE id = ?
            """)
        .params(
            approve ? "VERIFIED" : "REJECTED",
            note == null ? null : note.strip(),
            adminId,
            DatabaseUtc.write(now),
            accountId)
        .update();
    audit.admin(
        adminId,
        approve ? "BANK_ACCOUNT_VERIFIED" : "BANK_ACCOUNT_REJECTED",
        "BANK_ACCOUNT",
        accountId,
        note,
        account.bankName() + " " + account.accountNumberMasked());
    notifications.wallet(
        account.walletId(),
        adminId,
        "bank-account:" + accountId + ":" + (approve ? "verified" : "rejected"),
        approve ? "Tài khoản ngân hàng đã được xác minh" : "Tài khoản ngân hàng chưa được xác minh",
        FinanceNotifications.WALLET);
    return db.sql(SELECT + " WHERE a.id = ?")
        .param(accountId)
        .query((rs, row) -> map(rs, true))
        .single();
  }

  @Transactional(readOnly = true)
  public List<BankAccount> list(String status) {
    return db.sql(
            SELECT
                + " WHERE (? IS NULL OR a.status = ?) AND a.status <> 'REPLACED' ORDER BY a.id DESC LIMIT 200")
        .params(status, status)
        .query((rs, row) -> map(rs, true))
        .list();
  }

  private static final String SELECT =
      """
      SELECT a.*, u.full_name FROM worker_bank_accounts a
      JOIN worker_wallets w ON w.id = a.wallet_id
      JOIN worker_profiles p ON p.id = w.worker_profile_id
      JOIN users u ON u.id = p.user_id
      """;

  private static BankAccount map(ResultSet rs, boolean reveal) throws SQLException {
    String number = rs.getString("account_number");
    return new BankAccount(
        rs.getLong("id"),
        rs.getLong("wallet_id"),
        rs.getString("bank_name"),
        mask(number),
        reveal ? number : null,
        rs.getString("account_holder"),
        rs.getString("status"),
        rs.getString("review_note"),
        DatabaseUtc.read(rs, "reviewed_at"),
        DatabaseUtc.read(rs, "created_at"),
        rs.getString("full_name"));
  }
}
