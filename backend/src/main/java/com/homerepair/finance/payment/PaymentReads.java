package com.homerepair.finance.payment;

import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.payment.PaymentViews.CashView;
import com.homerepair.finance.payment.PaymentViews.DisputeView;
import com.homerepair.finance.payment.PaymentViews.RefundView;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Read models shared by customer, worker and admin views. */
@Component
public class PaymentReads {

  private final JdbcClient db;

  public PaymentReads(JdbcClient db) {
    this.db = db;
  }

  public Optional<CashView> latestCash(long invoiceId) {
    return db.sql("SELECT * FROM cash_payments WHERE invoice_id = ? ORDER BY id DESC LIMIT 1")
        .param(invoiceId)
        .query(PaymentReads::cash)
        .optional();
  }

  public List<RefundView> refunds(long invoiceId) {
    return db.sql("SELECT * FROM refunds WHERE invoice_id = ? ORDER BY id DESC")
        .param(invoiceId)
        .query(PaymentReads::refund)
        .list();
  }

  public Optional<DisputeView> latestDispute(long invoiceId) {
    return db.sql("SELECT * FROM payment_disputes WHERE invoice_id = ? ORDER BY id DESC LIMIT 1")
        .param(invoiceId)
        .query(PaymentReads::dispute)
        .optional();
  }

  public List<DisputeView> disputes(long invoiceId) {
    return db.sql("SELECT * FROM payment_disputes WHERE invoice_id = ? ORDER BY id DESC")
        .param(invoiceId)
        .query(PaymentReads::dispute)
        .list();
  }

  static CashView cash(ResultSet rs, int row) throws SQLException {
    return new CashView(
        rs.getLong("id"),
        rs.getString("status"),
        rs.getLong("amount"),
        rs.getObject("customer_amount", Long.class),
        DatabaseUtc.read(rs, "customer_confirmed_at"),
        rs.getObject("worker_amount", Long.class),
        DatabaseUtc.read(rs, "worker_confirmed_at"),
        DatabaseUtc.read(rs, "started_at"),
        DatabaseUtc.read(rs, "escalated_at"),
        rs.getString("resolution_note"));
  }

  public static RefundView refund(ResultSet rs, int row) throws SQLException {
    return new RefundView(
        rs.getLong("id"),
        rs.getLong("invoice_id"),
        rs.getString("kind"),
        rs.getString("method"),
        rs.getLong("amount"),
        rs.getLong("commissionable_amount"),
        rs.getLong("material_amount"),
        rs.getLong("commission_reversed"),
        rs.getString("status"),
        rs.getBoolean("provider_confirmed"),
        rs.getString("reason"),
        DatabaseUtc.read(rs, "created_at"),
        DatabaseUtc.read(rs, "completed_at"),
        DatabaseUtc.read(rs, "worker_confirmed_at"),
        DatabaseUtc.read(rs, "customer_confirmed_at"));
  }

  public static DisputeView dispute(ResultSet rs, int row) throws SQLException {
    return new DisputeView(
        rs.getLong("id"),
        rs.getLong("invoice_id"),
        rs.getLong("booking_id"),
        rs.getString("stage"),
        rs.getString("status"),
        rs.getString("opened_by_role"),
        rs.getString("reason"),
        rs.getLong("held_amount"),
        rs.getString("outcome"),
        rs.getString("resolution_note"),
        DatabaseUtc.read(rs, "created_at"),
        DatabaseUtc.read(rs, "resolved_at"));
  }
}
