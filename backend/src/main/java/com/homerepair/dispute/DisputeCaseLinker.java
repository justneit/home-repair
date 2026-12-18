package com.homerepair.dispute;

import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.event.BookingChanged;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.finance.payment.PaymentDisputeEvents;
import com.homerepair.notification.BusinessNotifications;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Keeps dispute cases in step with the older dispute entry points that remain available: the
 * booking "open dispute" action (completion disagreements) and the payment dispute on an invoice.
 * Each one gets (or joins) a case so administrators manage every dispute in one place; when such a
 * dispute is decided outside a case, the linked case is resolved with the same decision. Changes
 * made by the case workflow itself run inside {@link DisputeLinking#run} and are skipped here.
 */
@Component
class DisputeCaseLinker {

  private final DisputeStore store;
  private final JdbcClient db;
  private final BusinessNotifications business;
  private final Clock clock;

  DisputeCaseLinker(
      DisputeStore store, JdbcClient db, BusinessNotifications business, Clock clock) {
    this.clock = clock;
    this.store = store;
    this.db = db;
    this.business = business;
  }

  @EventListener
  void on(BookingChanged event) {
    if (DisputeLinking.active() || !event.statusChanged()) return;
    var booking = event.booking();
    Instant now = event.at().truncatedTo(ChronoUnit.MICROS);
    if (booking.getStatus() == BookingStatus.DISPUTED) {
      var opened =
          db.sql(
                  """
                  SELECT actor_id, actor_role, note FROM booking_events
                  WHERE booking_id = ? AND action = 'DISPUTE_OPENED' ORDER BY id DESC LIMIT 1
                  """)
              .param(booking.getId())
              .query((rs, n) ->
                  new Object[] {rs.getObject(1, Long.class), rs.getString(2), rs.getString(3)})
              .single();
      String role = (String) opened[1];
      Long actor = (Long) opened[0];
      if (actor == null || !(role.equals("CUSTOMER") || role.equals("WORKER"))) return;
      var active = store.activeForBooking(booking.getId());
      if (!active.isEmpty()) {
        var c = store.lock(active.getFirst().id());
        db.sql("UPDATE dispute_cases SET service_suspended = TRUE WHERE id = ?")
            .param(c.id())
            .update();
        store.entry(
            c.id(),
            actor,
            role,
            "STATEMENT",
            role,
            "Tạm dừng dịch vụ: " + text(opened[2]),
            null,
            null,
            now);
        store.touch(c.id(), now);
        return;
      }
      long id =
          create(
              booking.getId(),
              actor,
              role,
              "OTHER",
              text(opened[2]),
              event.previousStatus().name(),
              true,
              now);
      business.admins(
          actor,
          "dispute-case:" + id,
          "Có khiếu nại mới cần xử lý (#" + id + ")",
          "/admin/disputes/" + id,
          now);
    } else if (event.previousStatus() == BookingStatus.DISPUTED) {
      String note =
          db.sql("SELECT note FROM booking_events WHERE booking_id = ? ORDER BY id DESC LIMIT 1")
              .param(booking.getId())
              .query(String.class)
              .optional()
              .orElse(null);
      Long actor =
          db.sql(
                  "SELECT actor_id FROM booking_events WHERE booking_id = ? ORDER BY id DESC LIMIT 1")
              .param(booking.getId())
              .query(Long.class)
              .optional()
              .orElse(null);
      for (var c : store.activeForBooking(booking.getId())) {
        if (!c.serviceSuspended()) continue;
        resolveOutside(
            c.id(),
            actor,
            "Lịch dịch vụ đã được xử lý ngoài hồ sơ ("
                + booking.getStatus().name()
                + ")"
                + (note == null ? "" : ": " + note),
            now);
      }
    }
  }

  @EventListener
  void on(PaymentDisputeEvents.Opened event) {
    if (DisputeLinking.active()) return;
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var free =
        store.activeForBooking(event.bookingId()).stream()
            .filter(c -> c.paymentDisputeId() == null)
            .findFirst();
    if (free.isPresent()) {
      var c = store.lock(free.get().id());
      db.sql("UPDATE dispute_cases SET payment_dispute_id = ? WHERE id = ?")
          .params(event.disputeId(), c.id())
          .update();
      store.entry(
          c.id(),
          event.userId(),
          event.role(),
          "STATEMENT",
          event.role(),
          "Khiếu nại thanh toán: " + text(event.reason()),
          null,
          null,
          now);
      store.touch(c.id(), now);
      return;
    }
    String category =
        event.role().equals("WORKER")
            ? "PAYMENT_REFUSAL"
            : event.stage().equals("AFTER_PAYMENT") ? "REFUND" : "UNAUTHORIZED_CHARGE";
    String status =
        db.sql("SELECT status FROM bookings WHERE id = ?")
            .param(event.bookingId())
            .query(String.class)
            .single();
    long id;
    try {
      id =
          create(
              event.bookingId(),
              event.userId(),
              event.role(),
              category,
              text(event.reason()),
              status,
              false,
              now);
    } catch (com.homerepair.common.exception.ApiException duplicate) {
      return; // an active case of the same category exists and is already linked to a payment
      // dispute
    }
    db.sql("UPDATE dispute_cases SET payment_dispute_id = ? WHERE id = ?")
        .params(event.disputeId(), id)
        .update();
    // Finance already alerts administrators about the payment dispute (no second alert).
  }

  @EventListener
  void on(PaymentDisputeEvents.Resolved event) {
    if (DisputeLinking.active()) return;
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    var linked =
        db.sql(
                "SELECT id FROM dispute_cases WHERE payment_dispute_id = ? AND status IN "
                    + DisputeStore.ACTIVE_SQL)
            .param(event.disputeId())
            .query(Long.class)
            .list();
    for (long id : linked) {
      resolveOutside(
          id,
          event.adminId(),
          "Thanh toán được xử lý tại trang tài chính (" + event.outcome() + "): " + event.note(),
          now);
    }
  }

  private long create(
      long bookingId,
      long actor,
      String role,
      String category,
      String description,
      String bookingStatus,
      boolean suspended,
      Instant now) {
    var b =
        db.sql(
                """
                SELECT b.service_request_id, b.customer_id, p.user_id FROM bookings b
                JOIN worker_profiles p ON p.id = b.worker_profile_id WHERE b.id = ?
                """)
            .param(bookingId)
            .query((rs, n) -> new long[] {rs.getLong(1), rs.getLong(2), rs.getLong(3)})
            .single();
    long id =
        store.insertCase(
            bookingId,
            b[0],
            b[1],
            b[2],
            actor,
            role,
            category,
            description,
            null,
            bookingStatus,
            suspended,
            now);
    store.entry(id, actor, role, "SUBMITTED", "ALL", description, null, "OPEN", now);
    return id;
  }

  private void resolveOutside(long caseId, Long actor, String summary, Instant now) {
    var c = store.lock(caseId);
    if (!c.active()) return;
    String text = summary.length() > 1000 ? summary.substring(0, 1000) : summary;
    db.sql(
            """
            UPDATE dispute_cases SET resolution_summary = ?, resolution_actions = ?, resolved_by_id = ?,
              resolved_at = ?, evidence_requested_from = NULL, evidence_due_at = NULL WHERE id = ?
            """)
        .params(text, "Xử lý ngoài hồ sơ khiếu nại", actor, DatabaseUtc.write(now), caseId)
        .update();
    store.status(c, "RESOLVED", actor, "SYSTEM", text, now);
  }

  private static String text(Object value) {
    String s =
        value == null || value.toString().isBlank() ? "Không có mô tả." : value.toString().strip();
    return s.length() > 2000 ? s.substring(0, 2000) : s;
  }
}
