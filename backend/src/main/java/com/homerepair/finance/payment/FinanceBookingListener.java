package com.homerepair.finance.payment;

import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.enums.PaymentStatus;
import com.homerepair.booking.event.BookingChanged;
import com.homerepair.finance.policy.FinancePolicyService;
import com.homerepair.finance.support.FinanceNotifications;
import com.homerepair.finance.wallet.FinanceEligibility;
import com.homerepair.finance.wallet.WalletStore;
import java.time.Instant;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Keeps the financial side of a booking in step inside the booking transaction (request and booking
 * rows are already locked):
 *
 * <ul>
 *   <li>confirmation: re-validates financial eligibility under the wallet lock and reserves the
 *       estimated commission (a restriction rolls the acceptance back);
 *   <li>approved price adjustment: updates the reservation;
 *   <li>final amount fixed (awaiting payment, or a terminated booking with an inspection fee):
 *       issues the invoice;
 *   <li>cancellation, termination without fee, waived payment: releases the reservation.
 * </ul>
 */
@Component
public class FinanceBookingListener {

  private final WalletStore wallets;
  private final Reservations reservations;
  private final InvoiceStore invoices;
  private final FinancePolicyService policies;
  private final FinanceEligibility eligibility;
  private final FinanceNotifications notifications;

  public FinanceBookingListener(
      WalletStore wallets,
      Reservations reservations,
      InvoiceStore invoices,
      FinancePolicyService policies,
      FinanceEligibility eligibility,
      FinanceNotifications notifications) {
    this.wallets = wallets;
    this.reservations = reservations;
    this.invoices = invoices;
    this.policies = policies;
    this.eligibility = eligibility;
    this.notifications = notifications;
  }

  @EventListener
  public void onChanged(BookingChanged event) {
    Booking booking = event.booking();
    Instant now = event.at();
    if (event.created()) {
      reserve(booking, now);
      return;
    }
    if (event.priceChanged()) {
      var wallet = wallets.lockByProfile(booking.getWorker().getId());
      long increase =
          booking.estimatedCommission()
              - reservations.find(booking.getId()).map(Reservations.Reservation::amount).orElse(0L);
      if (increase > 0)
        FinanceEligibility.fail(
            eligibility.standing(wallet, policies.current()).blockersFor(increase));
      reservations.update(booking.getId(), booking.estimatedCommission(), now);
    }
    sync(booking, now);
  }

  /** Issues/reissues the invoice or releases the reservation to match the booking. */
  public void sync(Booking booking, Instant now) {
    var paymentStatus = booking.getPaymentStatus();
    boolean due =
        paymentStatus == PaymentStatus.PENDING
            && (booking.getStatus() == BookingStatus.AWAITING_PAYMENT
                || booking.getStatus() == BookingStatus.TERMINATED);
    if (due) {
      issue(booking, now);
    } else if (paymentStatus == PaymentStatus.NOT_REQUIRED
        || booking.getStatus() == BookingStatus.CANCELLED) {
      reservations.close(booking.getId(), "RELEASED", now);
      invoices
          .lockByBooking(booking.getId())
          .filter(invoice -> invoice.paidAmount() == 0 && !invoice.status().equals("WAIVED"))
          .ifPresent(invoice -> invoices.status(invoice.id(), "WAIVED", null, now));
    }
  }

  private void reserve(Booking booking, Instant now) {
    var wallet = wallets.lockByProfile(booking.getWorker().getId());
    var policy = policies.current();
    long estimate = booking.estimatedCommission();
    FinanceEligibility.fail(eligibility.standing(wallet, policy).blockersFor(estimate));
    reservations.create(booking.getId(), wallet.id(), policy.id(), estimate, now);
  }

  private void issue(Booking booking, Instant now) {
    boolean inspectionOnly = booking.getInspectionFeeCharged() != null;
    long labor = inspectionOnly ? 0 : booking.getFinalLaborCost();
    long inspection = inspectionOnly ? booking.getInspectionFeeCharged() : 0;
    var amounts =
        new InvoiceStore.Amounts(
            labor,
            booking.getFinalMaterialCost(),
            inspection,
            0,
            booking.getCommissionRateBps(),
            booking.getCommissionAmount());
    if (amounts.total() != booking.getPayableAmount()) {
      throw new IllegalStateException("Invoice total differs from booking " + booking.getId());
    }
    var existing = invoices.lockByBooking(booking.getId());
    if (existing.isEmpty()) {
      var wallet = wallets.lockByProfile(booking.getWorker().getId());
      long policyId =
          reservations
              .find(booking.getId())
              .map(Reservations.Reservation::policyId)
              .orElseGet(() -> policies.current().id());
      invoices.insert(
          booking.getId(), booking.getCustomer().getId(), wallet.id(), policyId, amounts, now);
      notifications.user(
          booking.getCustomer().getId(),
          null,
          "invoice:" + booking.getId() + ":issued",
          "Hóa đơn dịch vụ đã sẵn sàng để thanh toán",
          "/customer/requests/" + booking.getRequest().getId());
    } else {
      var invoice = existing.get();
      boolean changed =
          invoice.totalAmount() != amounts.total()
              || invoice.commissionAmount() != amounts.commission()
              || invoice.materialAmount() != amounts.material();
      if (changed && invoice.paidAmount() == 0) {
        invoices.reissue(invoice.id(), amounts, now);
      }
    }
    reservations.update(booking.getId(), amounts.commission(), now);
  }
}
