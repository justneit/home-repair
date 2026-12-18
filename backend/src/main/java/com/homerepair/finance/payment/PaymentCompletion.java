package com.homerepair.finance.payment;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.service.BookingPayments;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.ledger.Ledger;
import com.homerepair.finance.ledger.LedgerAccount;
import com.homerepair.finance.policy.FinancePolicyService;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.wallet.DebtBook;
import com.homerepair.finance.wallet.WalletStore;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finalizes a verified full payment exactly once: invoice PAID with a receipt, booking completed,
 * reservation consumed and the commission handled per method.
 *
 * <ul>
 *   <li>VNPay: the platform collected the money. Commission is retained and the rest is credited to
 *       the worker's pending earnings (settled later). Nothing is deducted from the wallet.
 *   <li>Cash: the worker collected the money. Commission is deducted from the deposit balance, then
 *       available earnings; the rest becomes commission debt with a due date. Cash earnings are
 *       never credited to the wallet.
 * </ul>
 *
 * <p>Callers hold the request, booking and invoice locks (in that order).
 */
@Component
public class PaymentCompletion {

  private static final DateTimeFormatter RECEIPT_DATE =
      DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

  private final JdbcClient db;
  private final InvoiceStore invoices;
  private final Reservations reservations;
  private final WalletStore wallets;
  private final DebtBook debts;
  private final Ledger ledger;
  private final FinancePolicyService policies;
  private final BookingPayments bookings;
  private final FinanceNotifications notifications;

  public PaymentCompletion(
      JdbcClient db,
      InvoiceStore invoices,
      Reservations reservations,
      WalletStore wallets,
      DebtBook debts,
      Ledger ledger,
      FinancePolicyService policies,
      BookingPayments bookings,
      FinanceNotifications notifications) {
    this.db = db;
    this.invoices = invoices;
    this.reservations = reservations;
    this.wallets = wallets;
    this.debts = debts;
    this.ledger = ledger;
    this.policies = policies;
    this.bookings = bookings;
    this.notifications = notifications;
  }

  @Transactional(propagation = Propagation.MANDATORY)
  public void finalize(Invoice invoice, String method, Actor actor, Instant now) {
    if (invoice.paid()) {
      throw new IllegalStateException("Invoice " + invoice.id() + " is already paid");
    }
    String receipt = "HMV-%s-%06d".formatted(RECEIPT_DATE.format(now), invoice.id());
    invoices.markPaid(invoice.id(), method, invoice.totalAmount(), receipt, now);
    var booking = bookings.completePayment(invoice.bookingId(), actor);
    reservations.close(invoice.bookingId(), "CONSUMED", now);
    var wallet = wallets.lock(invoice.walletId());
    long commission = invoice.commissionAmount();
    String key = "invoice-paid:" + invoice.id();
    long requestId = booking.getRequest().getId();
    if ("VNPAY".equals(method)) {
      long share = invoice.workerShare();
      ledger.post(
          new Ledger.Entry("ONLINE_PAYMENT", key, "Khách thanh toán VNPay, hóa đơn " + receipt)
              .wallet(wallet.id())
              .booking(invoice.bookingId())
              .invoice(invoice.id())
              .post(LedgerAccount.PROVIDER_CLEARING, invoice.totalAmount())
              .post(LedgerAccount.PLATFORM_COMMISSION, commission)
              .post(LedgerAccount.WORKER_PENDING, share));
      var settleAfter = now.plus(policies.current().settlementPeriod());
      db.sql(
              """
              INSERT INTO worker_earnings
                (invoice_id, booking_id, wallet_id, amount, remaining_amount, status, settle_after,
                 created_at)
              VALUES (?,?,?,?,?,'PENDING',?,?)
              """)
          .params(
              invoice.id(),
              invoice.bookingId(),
              wallet.id(),
              share,
              share,
              DatabaseUtc.write(settleAfter),
              DatabaseUtc.write(now))
          .update();
      notifications.wallet(
          wallet.id(),
          null,
          "earning:" + invoice.id(),
          "Thu nhập %s ₫ đang chờ đối soát".formatted(vnd(share)),
          FinanceNotifications.WALLET);
    } else if (commission > 0) {
      long fromDeposit = Math.min(wallet.deposit(), commission);
      long fromAvailable = Math.min(wallet.available(), commission - fromDeposit);
      long debt = commission - fromDeposit - fromAvailable;
      ledger.post(
          new Ledger.Entry(
                  "CASH_COMMISSION", key, "Phí nền tảng của đơn thanh toán tiền mặt " + receipt)
              .wallet(wallet.id())
              .booking(invoice.bookingId())
              .invoice(invoice.id())
              .post(LedgerAccount.WORKER_DEPOSIT, -fromDeposit)
              .post(LedgerAccount.WORKER_AVAILABLE, -fromAvailable)
              .post(LedgerAccount.WORKER_DEBT, debt)
              .post(LedgerAccount.PLATFORM_COMMISSION, commission));
      if (debt > 0) {
        var policy = policies.current();
        debts.open(
            wallet.id(),
            "COMMISSION",
            invoice.bookingId(),
            invoice.id(),
            debt,
            now,
            now.plus(policy.repaymentPeriod()));
        long total = wallet.debt() + debt;
        notifications.wallet(
            wallet.id(),
            null,
            "debt:" + invoice.id(),
            total >= policy.debtLimit()
                ? "Công nợ phí nền tảng đã chạm hạn mức – hãy nạp tiền để tiếp tục nhận việc"
                : "Ghi nhận công nợ phí nền tảng %s ₫".formatted(vnd(debt)),
            FinanceNotifications.WALLET);
      }
      notifications.wallet(
          wallet.id(),
          null,
          "commission:" + invoice.id(),
          "Đã khấu trừ phí nền tảng %s ₫ cho đơn tiền mặt".formatted(vnd(commission)),
          FinanceNotifications.WALLET);
    }
    notifications.user(
        invoice.customerId(),
        null,
        "invoice:" + invoice.id() + ":paid",
        "Thanh toán thành công – biên nhận " + receipt,
        "/customer/requests/" + requestId);
    notifications.wallet(
        wallet.id(),
        null,
        "invoice:" + invoice.id() + ":paid",
        "Khách hàng đã thanh toán đơn dịch vụ",
        "/worker/bookings/" + invoice.bookingId());
  }

  /**
   * Money arrived for an invoice that cannot take it (already paid, waived, a different amount): it
   * is held as a customer refund obligation and an excess refund is opened. No income or commission
   * is recorded.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public void excess(Invoice invoice, PaymentTxn txn, long amount, String why, Instant now) {
    ledger.post(
        new Ledger.Entry("EXCESS_PAYMENT", "excess:" + txn.txnRef(), why)
            .invoice(invoice.id())
            .booking(invoice.bookingId())
            .reference("PAYMENT_TRANSACTION", txn.id())
            .post(LedgerAccount.PROVIDER_CLEARING, amount)
            .post(LedgerAccount.CUSTOMER_REFUNDS_PAYABLE, amount));
    db.sql(
            """
            INSERT INTO refunds
              (invoice_id, payment_transaction_id, kind, method, amount, commissionable_amount,
               material_amount, status, reason, created_at, updated_at)
            VALUES (?,?,'EXCESS_PAYMENT','VNPAY',?,0,0,'PENDING',?,?,?)
            """)
        .params(invoice.id(), txn.id(), amount, why, DatabaseUtc.write(now), DatabaseUtc.write(now))
        .update();
    notifications.admins(
        null,
        "excess:" + txn.txnRef(),
        "Có khoản thanh toán thừa/trùng cần hoàn tiền",
        "/admin/finance/refunds");
    notifications.user(
        invoice.customerId(),
        null,
        "excess:" + txn.txnRef(),
        "Khoản thanh toán thừa sẽ được hoàn lại",
        "/customer/payments");
  }

  public static String vnd(long amount) {
    return String.format(java.util.Locale.GERMANY, "%,d", amount);
  }
}
