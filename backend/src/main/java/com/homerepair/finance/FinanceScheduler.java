package com.homerepair.finance;

import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.payment.PaymentTxnStore;
import com.homerepair.finance.payment.VnpayCallbacks;
import com.homerepair.finance.payout.SettlementService;
import com.homerepair.finance.support.FinanceNotifications;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Background financial jobs. Each job is idempotent and safe to run on several instances: work is
 * claimed with conditional updates, and money moves only through the services' own locking.
 * Disabled with {@code app.finance.scheduler.enabled=false} (automated tests call the services).
 */
@Component
@ConditionalOnProperty(
    name = "app.finance.scheduler.enabled",
    havingValue = "true",
    matchIfMissing = true)
public class FinanceScheduler {

  private static final Logger log = LoggerFactory.getLogger(FinanceScheduler.class);
  static final Duration CASH_REMINDER = Duration.ofHours(24);
  static final Duration CASH_ESCALATION = Duration.ofHours(72);

  private final SettlementService settlement;
  private final VnpayCallbacks callbacks;
  private final PaymentTxnStore txns;
  private final FinanceNotifications notifications;
  private final JdbcClient db;
  private final Clock clock;
  private final TransactionTemplate transactions;

  public FinanceScheduler(
      SettlementService settlement,
      VnpayCallbacks callbacks,
      PaymentTxnStore txns,
      FinanceNotifications notifications,
      JdbcClient db,
      Clock clock,
      PlatformTransactionManager manager) {
    this.settlement = settlement;
    this.callbacks = callbacks;
    this.txns = txns;
    this.notifications = notifications;
    this.db = db;
    this.clock = clock;
    this.transactions = new TransactionTemplate(manager);
    this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
  }

  @Scheduled(
      fixedDelayString = "${app.finance.scheduler.settlement-delay:5m}",
      initialDelayString = "${app.finance.scheduler.initial-delay:1m}")
  public void settle() {
    try {
      int settled = settlement.run();
      if (settled > 0) log.info("Settlement: {} earnings released", settled);
    } catch (RuntimeException ex) {
      log.error("Settlement run failed", ex);
    }
  }

  /** Queries VNPay for attempts whose link expired without a verified IPN. */
  @Scheduled(
      fixedDelayString = "${app.finance.scheduler.reconcile-delay:5m}",
      initialDelayString = "${app.finance.scheduler.initial-delay:1m}")
  public void reconcile() {
    for (long id : txns.stale(clock.instant())) {
      try {
        callbacks.reconcile(id);
      } catch (RuntimeException ex) {
        log.warn("Reconciliation of payment attempt {} failed: {}", id, ex.getMessage());
      }
    }
  }

  /**
   * Cash payments never confirm themselves: after 24 h both parties are reminded, after 72 h the
   * administrators are asked to review.
   */
  @Scheduled(
      fixedDelayString = "${app.finance.scheduler.reminder-delay:30m}",
      initialDelayString = "${app.finance.scheduler.initial-delay:1m}")
  public void remind() {
    Instant now = clock.instant();
    remindCash(now);
    escalateCash(now);
    notifyOverdueDebts(now);
  }

  void remindCash(Instant now) {
    var due =
        db.sql(
                """
                SELECT c.id, i.customer_id, i.wallet_id, i.booking_id FROM cash_payments c
                JOIN booking_invoices i ON i.id = c.invoice_id
                WHERE c.status IN ('AWAITING','MISMATCH') AND c.reminder_sent_at IS NULL
                  AND c.started_at < ? LIMIT 200
                """)
            .param(DatabaseUtc.write(now.minus(CASH_REMINDER)))
            .query(
                (rs, n) -> new long[] {rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)})
            .list();
    for (long[] c : due) {
      transactions.executeWithoutResult(status -> {
        int claimed =
            db.sql(
                    "UPDATE cash_payments SET reminder_sent_at = ? WHERE id = ? AND reminder_sent_at IS NULL")
                .params(DatabaseUtc.write(now), c[0])
                .update();
        if (claimed == 0) return;
        notifications.user(
            c[1],
            null,
            "cash:" + c[0] + ":reminder",
            "Nhắc nhở: xác nhận thanh toán tiền mặt cho đơn đặt dịch vụ",
            "/customer/payments");
        notifications.wallet(
            c[2],
            null,
            "cash:" + c[0] + ":reminder",
            "Nhắc nhở: xác nhận đã nhận tiền mặt của khách hàng",
            "/worker/bookings/" + c[3]);
      });
    }
  }

  void escalateCash(Instant now) {
    var due =
        db.sql(
                """
                SELECT id, invoice_id FROM cash_payments
                WHERE status IN ('AWAITING','MISMATCH') AND escalated_at IS NULL AND started_at < ?
                LIMIT 200
                """)
            .param(DatabaseUtc.write(now.minus(CASH_ESCALATION)))
            .query((rs, n) -> new long[] {rs.getLong(1), rs.getLong(2)})
            .list();
    for (long[] c : due) {
      transactions.executeWithoutResult(status -> {
        int claimed =
            db.sql(
                    "UPDATE cash_payments SET escalated_at = ? WHERE id = ? AND escalated_at IS NULL")
                .params(DatabaseUtc.write(now), c[0])
                .update();
        if (claimed == 0) return;
        notifications.admins(
            null,
            "cash:" + c[0] + ":escalated",
            "Thanh toán tiền mặt chưa được xác nhận sau 72 giờ",
            "/admin/finance/payments/" + c[1]);
      });
    }
  }

  void notifyOverdueDebts(Instant now) {
    var due =
        db.sql(
                """
                SELECT id, wallet_id FROM worker_debts
                WHERE status = 'OPEN' AND due_at < ? AND overdue_notified_at IS NULL LIMIT 200
                """)
            .param(DatabaseUtc.write(now))
            .query((rs, n) -> new long[] {rs.getLong(1), rs.getLong(2)})
            .list();
    for (long[] d : due) {
      transactions.executeWithoutResult(status -> {
        int claimed =
            db.sql(
                    "UPDATE worker_debts SET overdue_notified_at = ? WHERE id = ? AND overdue_notified_at IS NULL")
                .params(DatabaseUtc.write(now), d[0])
                .update();
        if (claimed == 0) return;
        notifications.wallet(
            d[1],
            null,
            "debt:" + d[0] + ":overdue",
            "Công nợ phí nền tảng đã quá hạn – bạn tạm thời không thể báo giá hoặc nhận việc mới",
            FinanceNotifications.WALLET);
      });
    }
  }
}
