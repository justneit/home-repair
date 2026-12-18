package com.homerepair.review;

import static com.homerepair.common.persistence.DatabaseUtc.*;

import com.homerepair.common.exception.*;
import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import com.homerepair.settings.SystemSettings;
import java.time.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReviewPolicy {
  private final JdbcClient db;
  private final Clock clock;
  private final NotificationService notices;
  private final SystemSettings settings;

  /** Submission window after completion (lenient after an administrator shortens it). */
  Duration submissionWindow() {
    return settings.lenientDuration(SystemSettings.Key.REVIEW_SUBMISSION_DAYS);
  }

  // The completion transition is authoritative even when a dispute was closed earlier.
  private static final String ELIGIBLE =
      """
      FROM bookings b JOIN booking_events e ON e.booking_id=b.id AND e.to_status='COMPLETED'
      AND e.from_status <> 'COMPLETED'
      WHERE b.status='COMPLETED' AND (
      (b.payment_status='PAID' AND e.action='PAYMENT_COMPLETED')
      OR (b.payment_status='NOT_REQUIRED' AND
      ((e.action='PAYMENT_WAIVED' AND b.payable_amount=0)
      OR (e.action='DISPUTE_RESOLVED' AND COALESCE(b.payable_amount,0)=0))))
      AND NOT EXISTS (SELECT 1 FROM payment_disputes d WHERE d.booking_id=b.id AND d.status='OPEN')
      """;

  boolean eligible(long booking) {
    var now = clock.instant();
    return db.sql(
            "SELECT e.created_at " + ELIGIBLE + " AND b.id=? AND e.created_at BETWEEN ? AND ?")
        .params(booking, write(now.minus(submissionWindow())), write(now))
        .query(LocalDateTime.class)
        .optional()
        .isPresent();
  }

  boolean editable(Instant created) {
    return !clock
        .instant()
        .isAfter(created.plus(settings.lenientDuration(SystemSettings.Key.REVIEW_EDIT_DAYS)));
  }

  long owner(long customer, long booking, boolean lock) {
    return db.sql(
            "SELECT w.user_id FROM bookings b JOIN worker_profiles w ON w.id=b.worker_profile_id WHERE b.id=? AND b.customer_id=?"
                + (lock ? " FOR UPDATE OF b" : ""))
        .params(booking, customer)
        .query(Long.class)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT1M")
  @Transactional
  public void remind() {
    var now = clock.instant();
    var rows =
        db.sql(
                "SELECT b.id,b.customer_id,b.service_request_id "
                    + ELIGIBLE
                    + """
                    AND e.created_at BETWEEN ? AND ?
                    AND NOT EXISTS (SELECT 1 FROM booking_reviews r WHERE r.booking_id=b.id)
                    AND NOT EXISTS (SELECT 1 FROM in_app_notifications n WHERE n.recipient_id=b.customer_id AND n.event_key=CONCAT('review-reminder:',b.id))
                    ORDER BY e.created_at LIMIT 200 FOR UPDATE OF b SKIP LOCKED
                    """)
            .params(write(now.minus(submissionWindow())), write(now.minus(Duration.ofDays(1))))
            .query((rs, i) -> new long[] {rs.getLong(1), rs.getLong(2), rs.getLong(3)})
            .list();
    for (var row : rows)
      notices.notify(
          row[1],
          0,
          new Notice(
              "review-reminder:" + row[0],
              "Bạn thấy dịch vụ vừa hoàn thành thế nào? Hãy đánh giá thợ.",
              "/customer/requests/" + row[2]),
          now);
  }
}
