package com.homerepair.booking.service;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.payment.CustomerPaymentPolicy;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.quotation.service.RequestExpiry;
import java.time.Duration;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The scan is advisory. Recheck under the usual request/booking locks, one transaction per item.
 */
@Component
@Slf4j
public class WorkflowExpiry {
  private final JdbcClient db;
  private final BookingWorkflow workflow;
  private final RequestExpiry requests;
  private final CustomerPaymentPolicy payments;
  private final BusinessNotifications notifications;
  private final TransactionTemplate transactions;

  public WorkflowExpiry(
      JdbcClient db,
      BookingWorkflow workflow,
      RequestExpiry requests,
      CustomerPaymentPolicy payments,
      BusinessNotifications notifications,
      PlatformTransactionManager manager) {
    this.db = db;
    this.workflow = workflow;
    this.requests = requests;
    this.payments = payments;
    this.notifications = notifications;
    transactions = new TransactionTemplate(manager);
    transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
  }

  @Scheduled(cron = "${app.workflow.expiry-cron:0 * * * * *}")
  public void run() {
    Instant now = workflow.now();
    var today = now.atZone(Booking.VIETNAM).toLocalDate();
    // Exact local appointment times are evaluated by JPA, as in quotation acceptance.
    var ids =
        db.sql(
                """
                SELECT r.id FROM service_requests r WHERE r.status='OPEN' AND
                 ((r.schedule_type='ASAP' AND r.updated_at<=?) OR (r.schedule_type='FLEXIBLE' AND r.updated_at<=?)
                  OR (r.schedule_type='TODAY' AND r.preferred_date<?) OR (r.schedule_type='SPECIFIC' AND r.preferred_date<=?) OR EXISTS (SELECT 1 FROM quotations q WHERE q.service_request_id=r.id
                    AND q.status='SUBMITTED' AND (q.appointment_date<=? OR q.updated_at<=?)))
                """)
            .params(
                DatabaseUtc.write(now.minus(Duration.ofHours(24))),
                DatabaseUtc.write(now.minus(Duration.ofDays(7))),
                today,
                today,
                now.plus(Duration.ofMinutes(30)).atZone(Booking.VIETNAM).toLocalDate(),
                DatabaseUtc.write(now.minus(Duration.ofHours(48))))
            .query(Long.class)
            .list();
    for (long id : ids) {
      try {
        requests.process(id);
      } catch (RuntimeException ex) {
        log.error("Expiry of request {} failed", id, ex);
      }
    }
    var stale =
        db.sql(
                """
                SELECT b.id,b.service_request_id FROM bookings b
                WHERE (b.status IN ('CONFIRMED','ON_THE_WAY') AND b.ends_at<=?)
                OR EXISTS (SELECT 1 FROM booking_reschedules s WHERE s.booking_id=b.id AND s.status='PENDING')
                """)
            .param(DatabaseUtc.write(now.minus(Duration.ofHours(24))))
            .query((rs, n) -> new Appointment(rs.getLong(1), rs.getLong(2)))
            .list();
    for (var item : stale) {
      try {
        transactions.executeWithoutResult(tx -> process(item));
      } catch (RuntimeException ex) {
        log.error("Expiry of booking {} failed", item.id(), ex);
      }
    }
  }

  @Scheduled(cron = "${app.workflow.payment-cron:0 */30 * * * *}")
  public void remindPayments() {
    payments.remind();
  }

  private record Appointment(long id, long request) {}

  private void process(Appointment item) {
    var booking = workflow.lock(item.request(), item.id());
    Instant now = workflow.now();
    boolean stale = !now.isBefore(booking.getEndsAt().plus(Duration.ofHours(24)));
    boolean expiredProposal = booking.pendingReschedule().filter(r -> r.expiredAt(now)).isPresent();
    boolean unused =
        stale
            && booking.getStatus() == BookingStatus.CONFIRMED
            && !db.sql(
                    "SELECT EXISTS (SELECT 1 FROM dispute_cases WHERE booking_id=? AND status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE'))")
                .param(item.id())
                .query(Boolean.class)
                .single();
    if (stale && booking.getStatus() == BookingStatus.ON_THE_WAY) {
      notifications.admins(
          0,
          "stale:travel:" + item.id(),
          "Lịch hẹn đã quá 24 giờ nhưng thợ vẫn đang di chuyển. Vui lòng kiểm tra.",
          "/admin/bookings/" + item.id(),
          now);
    }
    if (expiredProposal || unused) {
      workflow.change(
          item.request(),
          item.id(),
          Actor.system(),
          (b, at) -> {
            if (unused) b.expireUnusedAppointment(at);
          });
    }
  }
}
