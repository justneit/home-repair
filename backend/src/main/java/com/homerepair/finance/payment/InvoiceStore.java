package com.homerepair.finance.payment;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** SQL access to invoices. Locking order: request, booking, invoice, payment rows, wallet. */
@Component
public class InvoiceStore {

  /** Amounts of a (re)issued invoice. */
  public record Amounts(
      long labor, long material, long inspectionFee, long discount, int rateBps, long commission) {
    public long commissionable() {
      return labor + inspectionFee - discount;
    }

    public long total() {
      return commissionable() + material;
    }
  }

  private final JdbcClient db;

  public InvoiceStore(JdbcClient db) {
    this.db = db;
  }

  public Optional<Invoice> findByBooking(long bookingId) {
    return db.sql("SELECT * FROM booking_invoices WHERE booking_id = ?")
        .param(bookingId)
        .query(InvoiceStore::map)
        .optional();
  }

  public Invoice get(long id) {
    return db.sql("SELECT * FROM booking_invoices WHERE id = ?")
        .param(id)
        .query(InvoiceStore::map)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Invoice lock(long id) {
    return db.sql("SELECT * FROM booking_invoices WHERE id = ? FOR UPDATE")
        .param(id)
        .query(InvoiceStore::map)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public Optional<Invoice> lockByBooking(long bookingId) {
    return db.sql("SELECT * FROM booking_invoices WHERE booking_id = ? FOR UPDATE")
        .param(bookingId)
        .query(InvoiceStore::map)
        .optional();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void insert(
      long bookingId, long customerId, long walletId, long policyId, Amounts a, Instant now) {
    db.sql(
            """
            INSERT INTO booking_invoices
              (booking_id, customer_id, wallet_id, policy_id, labor_amount, material_amount,
               inspection_fee_amount, discount_amount, commissionable_amount, commission_rate_bps,
               commission_amount, total_amount, status, issued_at, updated_at)
            VALUES (?,?,?,?,?,?,?,?,?,?,?,?,'UNPAID',?,?)
            """)
        .params(
            bookingId,
            customerId,
            walletId,
            policyId,
            a.labor(),
            a.material(),
            a.inspectionFee(),
            a.discount(),
            a.commissionable(),
            a.rateBps(),
            a.commission(),
            a.total(),
            DatabaseUtc.write(now),
            DatabaseUtc.write(now))
        .update();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void reissue(long id, Amounts a, Instant now) {
    db.sql(
            """
            UPDATE booking_invoices SET labor_amount = ?, material_amount = ?,
              inspection_fee_amount = ?, discount_amount = ?, commissionable_amount = ?,
              commission_amount = ?, total_amount = ?, updated_at = ?
            WHERE id = ? AND paid_amount = 0
            """)
        .params(
            a.labor(),
            a.material(),
            a.inspectionFee(),
            a.discount(),
            a.commissionable(),
            a.commission(),
            a.total(),
            DatabaseUtc.write(now),
            id)
        .update();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void status(long id, String status, String method, Instant now) {
    db.sql(
            "UPDATE booking_invoices SET status = ?, payment_method = ?, updated_at = ? WHERE id = ?")
        .params(status, method, DatabaseUtc.write(now), id)
        .update();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void markPaid(long id, String method, long amount, String receipt, Instant now) {
    db.sql(
            """
            UPDATE booking_invoices SET status = 'PAID', payment_method = ?, paid_amount = ?,
              receipt_number = ?, paid_at = ?, updated_at = ?
            WHERE id = ? AND status <> 'PAID'
            """)
        .params(method, amount, receipt, DatabaseUtc.write(now), DatabaseUtc.write(now), id)
        .update();
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void addRefund(
      long id, long amount, long commissionable, long commissionReversed, Instant now) {
    db.sql(
            """
            UPDATE booking_invoices SET refunded_amount = refunded_amount + ?,
              refunded_commissionable = refunded_commissionable + ?,
              commission_reversed = commission_reversed + ?, updated_at = ?
            WHERE id = ?
            """)
        .params(amount, commissionable, commissionReversed, DatabaseUtc.write(now), id)
        .update();
  }

  static Invoice map(ResultSet rs, int row) throws SQLException {
    return new Invoice(
        rs.getLong("id"),
        rs.getLong("booking_id"),
        rs.getLong("customer_id"),
        rs.getLong("wallet_id"),
        rs.getLong("policy_id"),
        rs.getLong("labor_amount"),
        rs.getLong("material_amount"),
        rs.getLong("inspection_fee_amount"),
        rs.getLong("discount_amount"),
        rs.getLong("commissionable_amount"),
        rs.getInt("commission_rate_bps"),
        rs.getLong("commission_amount"),
        rs.getLong("total_amount"),
        rs.getString("status"),
        rs.getString("payment_method"),
        rs.getLong("paid_amount"),
        rs.getLong("refunded_amount"),
        rs.getLong("refunded_commissionable"),
        rs.getLong("commission_reversed"),
        rs.getString("receipt_number"),
        DatabaseUtc.read(rs, "issued_at"),
        DatabaseUtc.read(rs, "paid_at"));
  }
}
