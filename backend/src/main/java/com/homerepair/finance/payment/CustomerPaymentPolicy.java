package com.homerepair.finance.payment;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CustomerPaymentPolicy {
  private final JdbcClient db;
  private final Clock clock;
  private final NotificationService notices;
  private static final Duration LIMIT = Duration.ofHours(72);
  private static final String DUE =
      """
      FROM booking_invoices i JOIN bookings b ON b.id=i.booking_id
      WHERE i.status='UNPAID' AND b.payment_status='PENDING' AND i.issued_at<=?
        AND NOT EXISTS (SELECT 1 FROM dispute_cases d WHERE d.booking_id=b.id
          AND d.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE'))
      """;

  public void requireEligible(long customer) {
    if (db.sql("SELECT EXISTS (SELECT 1 " + DUE + " AND i.customer_id=?)")
        .params(DatabaseUtc.write(clock.instant().minus(LIMIT)), customer)
        .query(Boolean.class)
        .single()) throw new ApiException(ErrorCode.CUSTOMER_PAYMENT_OVERDUE);
  }

  private record Due(long id, long customer, long request, Instant issued) {}

  @Transactional
  public void remind() {
    Instant now = clock.instant();
    var invoices =
        db.sql("SELECT i.id,i.customer_id,b.service_request_id,i.issued_at " + DUE)
            .param(DatabaseUtc.write(now.minus(Duration.ofHours(24))))
            .query((rs, n) ->
                new Due(
                    rs.getLong(1), rs.getLong(2), rs.getLong(3), DatabaseUtc.read(rs, "issued_at")))
            .list();
    for (var item : invoices) {
      boolean blocked = !item.issued().plus(LIMIT).isAfter(now);
      notices.notify(
          item.customer(),
          0,
          new Notice(
              "invoice:" + item.id() + ":late:" + blocked,
              blocked
                  ? "Hóa đơn quá hạn 72 giờ. Vui lòng thanh toán để đặt lịch mới."
                  : "Hóa đơn chưa thanh toán sau 24 giờ. Vui lòng thanh toán trước mốc 72 giờ để tiếp tục đặt lịch.",
              "/customer/requests/" + item.request()),
          now);
    }
  }
}
