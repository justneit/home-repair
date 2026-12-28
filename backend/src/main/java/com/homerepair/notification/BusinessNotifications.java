package com.homerepair.notification;

import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.entity.BookingEvent;
import com.homerepair.notification.NotificationService.Notice;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.servicerequest.entity.ServiceRequest;
import java.time.Instant;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class BusinessNotifications {
  private final JdbcClient db;
  private final NotificationService notifications;

  public BusinessNotifications(JdbcClient db, NotificationService notifications) {
    this.db = db;
    this.notifications = notifications;
  }

  public void matchingRequest(ServiceRequest request, Instant at, String event) {
    // Uses the same active category, current approval, availability and area rules as job
    // discovery.
    var address = request.getAddress();
    var recipients =
        db.sql(
                """
                SELECT DISTINCT p.user_id FROM worker_profiles p
                JOIN users u ON u.id = p.user_id
                JOIN worker_application_categories c ON c.application_id = p.approved_application_id
                JOIN service_categories category ON category.id = c.category_id
                JOIN worker_service_areas a ON a.worker_profile_id = p.id
                WHERE u.status = 'ACTIVE' AND p.verification_status = 'APPROVED' AND p.availability = 'AVAILABLE'
                AND c.category_id = ? AND category.active = TRUE
                AND a.province_code = ? AND (a.ward_code = '' OR a.ward_code = ?)
                ORDER BY p.user_id
                """)
            .params(request.getCategory().getId(), address.getProvinceCode(), address.getWardCode())
            .query(Long.class)
            .list();
    for (long worker : recipients) {
      notifications.notify(
          worker,
          request.getCustomer().getId(),
          new Notice(
              "request:" + request.getId() + ":" + event,
              "Có yêu cầu dịch vụ phù hợp",
              "/worker/jobs/" + request.getId(),
              "/worker/jobs",
              null),
          at);
    }
  }

  public void quotation(
      Quotation quote, boolean workerActed, String event, String title, Instant at) {
    long customer = quote.getRequest().getCustomer().getId();
    long worker = quote.getWorker().getUser().getId();
    String destination =
        workerActed
            ? "/customer/requests/" + quote.getRequest().getId()
            : "/worker/quotations/" + quote.getId();
    notifications.notify(
        workerActed ? customer : worker,
        workerActed ? worker : customer,
        new Notice(
            "quotation:" + quote.getId() + ":" + event + ":" + quote.getRevision(),
            title,
            destination),
        at);
  }

  public void bookingCreated(Booking booking, long actor, Instant at) {
    bookingNotice(booking, actor, "created", "Đã đặt lịch dịch vụ", at);
  }

  public void bookingEvent(Booking booking, BookingEvent event) {
    String title =
        switch (event.getAction()) {
          case CREATED -> "Đã đặt lịch dịch vụ";
          case DEPARTED -> "Thợ đang đến";
          case CONTACT_REQUESTED -> "Bên còn lại đang chờ tại điểm hẹn. Vui lòng liên hệ ngay.";
          case CHECKED_IN -> "Thợ báo đã đến. Chỉ đưa mã xác nhận khi đã gặp đúng thợ.";
          case ARRIVED -> "Thợ đã đến";
          case WORK_STARTED -> "Đã bắt đầu dịch vụ";
          case ADJUSTMENT_PROPOSED -> "Có đề xuất điều chỉnh báo giá";
          case ADJUSTMENT_APPROVED -> "Đã duyệt điều chỉnh báo giá";
          case ADJUSTMENT_REJECTED -> "Đã từ chối điều chỉnh báo giá";
          case ADJUSTMENT_WITHDRAWN -> "Đã rút đề xuất điều chỉnh báo giá";
          case RESCHEDULE_PROPOSED -> "Có đề xuất đổi lịch";
          case RESCHEDULE_ACCEPTED -> "Đã chấp nhận đổi lịch";
          case RESCHEDULE_REJECTED -> "Đã từ chối đổi lịch";
          case RESCHEDULE_EXPIRED -> "Đề xuất đổi lịch hết hạn. Lịch đã xác nhận vẫn được giữ.";
          case RESCHEDULE_WITHDRAWN -> "Đã rút đề xuất đổi lịch";
          case COMPLETION_SUBMITTED -> "Thợ đã gửi kết quả dịch vụ";
          case COMPLETION_CONFIRMED -> "Khách hàng đã xác nhận kết quả";
          case ISSUE_REPORTED -> "Có phản hồi về kết quả dịch vụ";
          case CANCELLED ->
              event.getActor() == null
                  ? "Lịch hẹn không được thực hiện đã tự đóng, không phát sinh phí."
                  : "Lịch dịch vụ đã bị hủy";
          case NO_SHOW_REPORTED -> "Đã ghi nhận vắng mặt tại lịch hẹn";
          case TERMINATED -> "Dịch vụ đã dừng";
          case DISPUTE_OPENED -> "Đã mở tranh chấp dịch vụ";
          case PAYMENT_COMPLETED -> "Đã thanh toán dịch vụ";
          case DISPUTE_RESOLVED -> "Tranh chấp đã được giải quyết";
          case SETTLEMENT_REVISED -> "Số tiền thanh toán đã được điều chỉnh";
          case PAYMENT_WAIVED -> "Dịch vụ không cần thanh toán";
          case ADMIN_CANCELLED -> "Quản trị viên đã hủy lịch dịch vụ";
          case SERVICE_RESUMED -> "Dịch vụ được tiếp tục theo quyết định xử lý tranh chấp";
        };
    long actor = event.getActor() == null ? 0 : event.getActor().getId();
    bookingNotice(booking, actor, "event:" + event.getId(), title, event.getCreatedAt());
    // Administrators are alerted by the dispute case created for the booking dispute.
  }

  public void serviceCompleted(Booking booking, long actor, Instant at) {
    bookingNotice(booking, actor, "completed", "Dịch vụ đã hoàn thành", at);
  }

  private void bookingNotice(Booking booking, long actor, String event, String title, Instant at) {
    long customer = booking.getCustomer().getId();
    long worker = booking.getWorker().getUser().getId();
    notifications.notify(
        customer,
        actor,
        new Notice(
            "booking:" + booking.getId() + ":" + event,
            title,
            "/customer/requests/" + booking.getRequest().getId()),
        at);
    notifications.notify(
        worker,
        actor,
        new Notice(
            "booking:" + booking.getId() + ":" + event,
            title,
            "/worker/bookings/" + booking.getId()),
        at);
  }

  /**
   * Alerts every active administrator once per {@code key} (e.g. a new verification application or
   * dispute). The actor is never notified of their own action.
   */
  public void admins(long actor, String key, String title, String destination, Instant at) {
    var admins =
        db.sql("SELECT id FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE' ORDER BY id")
            .query(Long.class)
            .list();
    for (long admin : admins) {
      notifications.notify(admin, actor, new Notice(key, title, destination), at);
    }
  }

  public void verification(long worker, long admin, long application, String decision, Instant at) {
    String title =
        switch (decision) {
          case "APPROVED" -> "Hồ sơ thợ đã được duyệt";
          case "REJECTED" -> "Hồ sơ thợ chưa được duyệt";
          default -> "Xác minh hồ sơ thợ đã bị thu hồi";
        };
    notifications.notify(
        worker,
        admin,
        new Notice("verification:" + application + ":" + decision, title, "/worker/verification"),
        at);
  }
}
