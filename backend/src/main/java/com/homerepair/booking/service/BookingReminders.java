package com.homerepair.booking.service;

import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingReminders {
  private final JdbcClient db;
  private final Clock clock;
  private final NotificationService notices;
  private final BusinessNotifications business;

  public BookingReminders(
      JdbcClient db, Clock clock, NotificationService notices, BusinessNotifications business) {
    this.db = db;
    this.clock = clock;
    this.notices = notices;
    this.business = business;
  }

  private record Reminder(
      long id,
      long request,
      long customer,
      long worker,
      String status,
      Instant start,
      Instant submitted) {}

  @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT5M")
  @Transactional
  public void send() {
    Instant now = clock.instant();
    db.sql(
            """
            SELECT b.id,b.service_request_id,b.customer_id,w.user_id,b.status,b.starts_at,b.completion_submitted_at
            FROM bookings b JOIN worker_profiles w ON w.id=b.worker_profile_id
            WHERE ((b.status IN ('CONFIRMED','ON_THE_WAY') OR (b.status='IN_PROGRESS'
                AND b.completion_submitted_at < b.starts_at)) AND b.starts_at BETWEEN ? AND ?)
            OR (b.status='AWAITING_CONFIRMATION' AND b.completion_submitted_at<=?)
            """)
        .params(
            DatabaseUtc.write(now.minus(Duration.ofMinutes(30))),
            DatabaseUtc.write(now.plus(Duration.ofHours(1))),
            DatabaseUtc.write(now.minus(Duration.ofHours(2))))
        .query((rs, n) ->
            new Reminder(
                rs.getLong(1),
                rs.getLong(2),
                rs.getLong(3),
                rs.getLong(4),
                rs.getString(5),
                DatabaseUtc.read(rs, "starts_at"),
                DatabaseUtc.read(rs, "completion_submitted_at")))
        .list()
        .forEach(r -> remind(r, now));

    db.sql(
            """
            SELECT id,customer_id,updated_at FROM service_requests
            WHERE status='OPEN' AND schedule_type IN ('SPECIFIC','FLEXIBLE') AND active_quotation_count=0 AND updated_at<=?
            """)
        .param(DatabaseUtc.write(now.minus(Duration.ofHours(24))))
        .query((rs, n) ->
            new long[] {
              rs.getLong(1), rs.getLong(2), DatabaseUtc.read(rs, "updated_at").getEpochSecond()
            })
        .list()
        .forEach(r ->
            notices.notify(
                r[1],
                0,
                new Notice(
                    "request:waiting:" + r[0] + ":" + r[2],
                    "Chưa có báo giá sau 24 giờ. Hãy cập nhật mô tả, lịch hẹn hoặc đóng yêu cầu nếu đã tìm được thợ.",
                    "/customer/requests/" + r[0]),
                now));
  }

  private void remind(Reminder r, Instant now) {
    String key = "booking:" + r.id() + ":";
    String link = "/customer/requests/" + r.request();
    if (r.submitted() != null && r.status().equals("AWAITING_CONFIRMATION")) {
      long hours = Duration.between(r.submitted(), now).toHours();
      int stage = hours >= 72 ? 72 : hours >= 48 ? 48 : hours >= 24 ? 24 : 2;
      key += "review:" + r.submitted().toEpochMilli() + ":" + stage;
      if (stage == 72) {
        business.admins(
            0,
            key,
            "Lịch #" + r.id() + " đã chờ nghiệm thu 72 giờ. Vui lòng kiểm tra.",
            "/admin/bookings/" + r.id(),
            now);
      } else {
        notices.notify(
            r.customer(),
            0,
            new Notice(
                key,
                "Đã chờ " + stage + " giờ. Hãy xác nhận kết quả sửa chữa hoặc báo vấn đề.",
                link),
            now);
      }
    } else {
      boolean due = !r.start().isAfter(now);
      key += "appointment:" + r.start().toEpochMilli() + ":" + due;
      String title =
          due
              ? "Đã đến giờ hẹn. Hãy liên lạc với bên còn lại nếu chưa gặp nhau."
              : "Sắp đến giờ hẹn sửa chữa trong vòng một giờ.";
      notices.notify(r.customer(), 0, new Notice(key, title, link), now);
      notices.notify(r.worker(), 0, new Notice(key, title, "/worker/bookings/" + r.id()), now);
    }
  }
}
