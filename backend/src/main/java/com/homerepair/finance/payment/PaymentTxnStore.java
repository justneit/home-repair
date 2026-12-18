package com.homerepair.finance.payment;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** SQL access to VNPay attempts and the provider exchange log. */
@Component
public class PaymentTxnStore {

  private static final SecureRandom RANDOM = new SecureRandom();
  private final JdbcClient db;

  public PaymentTxnStore(JdbcClient db) {
    this.db = db;
  }

  /** A new unique, alphanumeric merchant reference (VNPay requires it unique per day). */
  public static String newReference(String prefix) {
    return prefix
        + Long.toString(System.currentTimeMillis(), 36).toUpperCase(Locale.ROOT)
        + Integer.toString(RANDOM.nextInt(36 * 36 * 36 * 36), 36).toUpperCase(Locale.ROOT);
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public long insert(
      String purpose,
      Long invoiceId,
      Long depositId,
      long payerId,
      String mode,
      String txnRef,
      long amount,
      String createDate,
      String clientIp,
      Instant expiresAt,
      Instant now) {
    var key = new GeneratedKeyHolder();
    db.sql(
            """
            INSERT INTO payment_transactions
              (purpose, invoice_id, deposit_id, payer_id, provider_mode, txn_ref, amount, status,
               create_date, client_ip, expires_at, created_at)
            VALUES (?,?,?,?,?,?,?,'PENDING',?,?,?,?)
            """)
        .params(
            purpose,
            invoiceId,
            depositId,
            payerId,
            mode,
            txnRef,
            amount,
            createDate,
            clientIp,
            DatabaseUtc.write(expiresAt),
            DatabaseUtc.write(now))
        .update(key);
    return key.getKey().longValue();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void setUrl(long id, String url) {
    db.sql("UPDATE payment_transactions SET payment_url = ? WHERE id = ?").params(url, id).update();
  }

  public Optional<PaymentTxn> byRef(String txnRef) {
    return db.sql("SELECT * FROM payment_transactions WHERE txn_ref = ?")
        .param(txnRef)
        .query(PaymentTxnStore::map)
        .optional();
  }

  public PaymentTxn get(long id) {
    return db.sql("SELECT * FROM payment_transactions WHERE id = ?")
        .param(id)
        .query(PaymentTxnStore::map)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public PaymentTxn lock(long id) {
    return db.sql("SELECT * FROM payment_transactions WHERE id = ? FOR UPDATE")
        .param(id)
        .query(PaymentTxnStore::map)
        .single();
  }

  public List<PaymentTxn> forInvoice(long invoiceId) {
    return db.sql("SELECT * FROM payment_transactions WHERE invoice_id = ? ORDER BY id DESC")
        .param(invoiceId)
        .query(PaymentTxnStore::map)
        .list();
  }

  public Optional<PaymentTxn> forDeposit(long depositId) {
    return db.sql("SELECT * FROM payment_transactions WHERE deposit_id = ?")
        .param(depositId)
        .query(PaymentTxnStore::map)
        .optional();
  }

  /** Pending attempts whose link expired at least {@code before}. */
  public List<Long> stale(Instant before) {
    return db.sql(
            """
            SELECT id FROM payment_transactions WHERE status = 'PENDING' AND expires_at < ?
            ORDER BY id LIMIT 100
            """)
        .param(DatabaseUtc.write(before))
        .query(Long.class)
        .list();
  }

  /** Records the provider's verified result. */
  @Transactional(propagation = Propagation.MANDATORY)
  public void result(
      long id,
      String status,
      String providerTxnNo,
      String bankCode,
      String responseCode,
      String transactionStatus,
      String payDate,
      long excess,
      String source,
      String failure,
      Instant now) {
    db.sql(
            """
            UPDATE payment_transactions SET status = ?, provider_txn_no = ?, bank_code = ?,
              response_code = ?, transaction_status = ?, pay_date = ?, excess_amount = ?,
              result_source = ?, failure_reason = ?, processed_at = ?, last_checked_at = ?
            WHERE id = ?
            """)
        .params(
            status,
            providerTxnNo,
            bankCode,
            responseCode,
            transactionStatus,
            payDate,
            excess,
            source,
            failure,
            DatabaseUtc.write(now),
            DatabaseUtc.write(now),
            id)
        .update();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void checked(long id, Instant now) {
    db.sql("UPDATE payment_transactions SET last_checked_at = ? WHERE id = ?")
        .params(DatabaseUtc.write(now), id)
        .update();
  }

  /**
   * Evidence of every provider exchange (no secrets: hashes are not logged). Written in its own
   * transaction so it survives a rollback of the processing.
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void event(
      String txnRef, String kind, boolean valid, String outcome, String payload, Instant now) {
    String body = payload == null ? "" : payload.replaceAll("vnp_SecureHash=[0-9a-fA-F]+", "");
    db.sql(
            """
            INSERT INTO payment_provider_events (txn_ref, kind, signature_valid, outcome, payload, created_at)
            VALUES (?,?,?,?,?,?)
            """)
        .params(
            txnRef == null || txnRef.length() > 100 ? null : txnRef,
            kind,
            valid,
            outcome,
            body.length() > 4000 ? body.substring(0, 4000) : body,
            DatabaseUtc.write(now))
        .update();
  }

  static PaymentTxn map(ResultSet rs, int row) throws SQLException {
    return new PaymentTxn(
        rs.getLong("id"),
        rs.getString("purpose"),
        rs.getObject("invoice_id", Long.class),
        rs.getObject("deposit_id", Long.class),
        rs.getLong("payer_id"),
        rs.getString("provider_mode"),
        rs.getString("txn_ref"),
        rs.getLong("amount"),
        rs.getString("status"),
        rs.getString("payment_url"),
        rs.getString("create_date"),
        rs.getString("client_ip"),
        DatabaseUtc.read(rs, "expires_at"),
        rs.getString("provider_txn_no"),
        rs.getString("bank_code"),
        rs.getString("response_code"),
        rs.getString("transaction_status"),
        rs.getString("pay_date"),
        rs.getLong("excess_amount"),
        rs.getString("result_source"),
        rs.getString("failure_reason"),
        DatabaseUtc.read(rs, "created_at"),
        DatabaseUtc.read(rs, "processed_at"));
  }
}
