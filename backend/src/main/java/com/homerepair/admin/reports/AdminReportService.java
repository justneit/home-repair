package com.homerepair.admin.reports;

import static com.homerepair.admin.reports.ReportModel.col;
import static com.homerepair.admin.reports.ReportModel.percent;
import static com.homerepair.admin.reports.ReportModel.round1;
import static com.homerepair.admin.reports.ReportModel.round2;

import com.homerepair.admin.reports.ReportModel.Line;
import com.homerepair.admin.reports.ReportModel.Metric;
import com.homerepair.admin.reports.ReportModel.Report;
import com.homerepair.admin.reports.ReportModel.Series;
import com.homerepair.admin.reports.ReportModel.Table;
import com.homerepair.admin.reports.ReportModel.Unit;
import com.homerepair.admin.support.ReportPeriod;
import com.homerepair.admin.support.ReportPeriod.Granularity;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reporting aggregates, computed in the database from operational tables and the finance ledger.
 * Every report uses the same conventions (see docs/admin.md):
 *
 * <ul>
 *   <li>Periods are whole Vietnam days, {@code [start, end)}; an event belongs to the period of its
 *       own timestamp (registration, request creation, booking confirmation, payment, ...).
 *   <li>Booking outcomes use the cohort of bookings confirmed in the period: completion rate =
 *       completed / closed (completed + cancelled + terminated); open bookings are excluded from
 *       the denominator. Cancellations are attributed by closure reason.
 *   <li>Money is in VND. GMV, commission, worker earnings, deposits and withdrawals are separate
 *       figures and are never added together; deposits are worker funds, not revenue.
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class AdminReportService {

  public record Filters(Long categoryId, String province, String bookingStatus) {
    public static final Filters NONE = new Filters(null, null, null);
  }

  public static final Set<String> KINDS =
      Set.of("users", "services", "workers", "finance", "quality");

  private static final Set<String> BOOKING_STATUSES =
      Set.of(
          "CONFIRMED",
          "ON_THE_WAY",
          "ARRIVED",
          "IN_PROGRESS",
          "AWAITING_CONFIRMATION",
          "AWAITING_PAYMENT",
          "COMPLETED",
          "CANCELLED",
          "TERMINATED",
          "DISPUTED");

  /** Request/booking filters (alias r = service_requests, b = bookings). */
  static final String REQUEST_FILTER =
      " AND (:cat IS NULL OR r.service_category_id = :cat) AND (:prov IS NULL OR r.province_code = :prov)";

  static final String BOOKING_FILTER =
      REQUEST_FILTER + " AND (:bstatus IS NULL OR b.status = :bstatus)";

  private final JdbcClient db;
  private final Clock clock;

  public AdminReportService(JdbcClient db, Clock clock) {
    this.db = db;
    this.clock = clock;
  }

  public ReportPeriod period(LocalDate from, LocalDate to) {
    return ReportPeriod.of(from, to, clock, 30);
  }

  public Filters filters(Long categoryId, String province, String bookingStatus) {
    if (categoryId != null
        && db.sql("SELECT COUNT(*) FROM service_categories WHERE id = ?")
                .param(categoryId)
                .query(Long.class)
                .single()
            == 0) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("categoryId", "Danh mục không tồn tại."));
    }
    if (province != null && !province.matches("[0-9A-Za-z_-]{1,20}")) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("province", "Mã tỉnh không hợp lệ."));
    }
    if (bookingStatus != null && !BOOKING_STATUSES.contains(bookingStatus)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("status", "Trạng thái không hợp lệ."));
    }
    return new Filters(categoryId, province, bookingStatus);
  }

  public Report report(String kind, ReportPeriod period, Granularity granularity, Filters filters) {
    return switch (kind) {
      case "users" -> users(period, granularity);
      case "services" -> services(period, granularity, filters);
      case "workers" -> workers(period, filters);
      case "finance" -> finance(period, granularity);
      case "quality" -> quality(period, granularity, filters);
      default ->
          throw new ApiException(
              ErrorCode.VALIDATION_ERROR, Map.of("kind", "Loại báo cáo không hợp lệ."));
    };
  }

  // --- users
  // ---------------------------------------------------------------------------------------

  Report users(ReportPeriod p, Granularity g) {
    var prev = p.previous();
    long customers = count("SELECT COUNT(*) FROM users WHERE role = 'CUSTOMER'", Map.of());
    long workers = count("SELECT COUNT(*) FROM users WHERE role = 'WORKER'", Map.of());
    long verified =
        count(
            "SELECT COUNT(*) FROM worker_profiles wp JOIN users u ON u.id = wp.user_id WHERE wp.verification_status = 'APPROVED'",
            Map.of());
    long pending =
        count(
            "SELECT COUNT(*) FROM worker_verification_applications WHERE status = 'PENDING'",
            Map.of());
    long suspended = count("SELECT COUNT(*) FROM users WHERE status = 'SUSPENDED'", Map.of());
    String newUsers =
        "SELECT COUNT(*) FROM users WHERE role = :role AND created_at >= :start AND created_at < :end";
    long newCustomers = count(newUsers, range(p, Map.of("role", "CUSTOMER")));
    long newWorkers = count(newUsers, range(p, Map.of("role", "WORKER")));
    String decisions =
        """
        SELECT COUNT(*) FROM worker_verification_events
        WHERE action = :action AND created_at >= :start AND created_at < :end
        """;
    long approved = count(decisions, range(p, Map.of("action", "APPROVED")));
    long rejected = count(decisions, range(p, Map.of("action", "REJECTED")));
    long approvedPrev = count(decisions, range(prev, Map.of("action", "APPROVED")));
    long rejectedPrev = count(decisions, range(prev, Map.of("action", "REJECTED")));

    var metrics =
        List.of(
            Metric.of("totalCustomers", "Tổng khách hàng", Unit.COUNT, customers).note("Hiện tại"),
            Metric.of("totalWorkers", "Tổng thợ", Unit.COUNT, workers).note("Hiện tại"),
            Metric.of("verifiedWorkers", "Thợ đã xác minh", Unit.COUNT, verified).note("Hiện tại"),
            Metric.of("pendingVerifications", "Hồ sơ chờ duyệt", Unit.COUNT, pending)
                .note("Hiện tại"),
            Metric.of("suspendedAccounts", "Tài khoản bị tạm khóa", Unit.COUNT, suspended)
                .note("Hiện tại"),
            Metric.of("newCustomers", "Khách hàng mới", Unit.COUNT, newCustomers)
                .compare(count(newUsers, range(prev, Map.of("role", "CUSTOMER")))),
            Metric.of("newWorkers", "Thợ mới", Unit.COUNT, newWorkers)
                .compare(count(newUsers, range(prev, Map.of("role", "WORKER")))),
            Metric.of("verificationApproved", "Hồ sơ được duyệt", Unit.COUNT, approved)
                .compare(approvedPrev),
            Metric.of("verificationRejected", "Hồ sơ bị từ chối", Unit.COUNT, rejected)
                .compare(rejectedPrev),
            Metric.of(
                    "approvalRate",
                    "Tỷ lệ duyệt hồ sơ",
                    Unit.PERCENT,
                    percent(approved, approved + rejected))
                .compare(percent(approvedPrev, approvedPrev + rejectedPrev))
                .note("Duyệt ÷ (duyệt + từ chối) trong kỳ"));

    var labels = buckets(p, g);
    var series =
        List.of(
            new Series(
                "registrations",
                "Đăng ký mới",
                Unit.COUNT,
                labels,
                List.of(
                    new Line(
                        "customers",
                        "Khách hàng",
                        bucketed(
                            labels,
                            bucketCounts("users", "created_at", g, p, " AND role = 'CUSTOMER'"))),
                    new Line(
                        "workers",
                        "Thợ",
                        bucketed(
                            labels,
                            bucketCounts("users", "created_at", g, p, " AND role = 'WORKER'"))))));

    var statusRows =
        db.sql(
                """
                SELECT role, status, COUNT(*) FROM users WHERE role IN ('CUSTOMER','WORKER')
                GROUP BY role, status ORDER BY role, status
                """)
            .query(
                (rs, n) -> Arrays.<Object>asList(rs.getString(1), rs.getString(2), rs.getLong(3)))
            .list();
    var verificationRows =
        db.sql(
                """
                SELECT wp.verification_status, wp.availability, COUNT(*) FROM worker_profiles wp
                JOIN users u ON u.id = wp.user_id GROUP BY wp.verification_status, wp.availability
                ORDER BY wp.verification_status, wp.availability
                """)
            .query(
                (rs, n) -> Arrays.<Object>asList(rs.getString(1), rs.getString(2), rs.getLong(3)))
            .list();
    var tables =
        List.of(
            new Table(
                "accountStatus",
                "Phân bố trạng thái tài khoản (hiện tại)",
                List.of(
                    col("role", "Vai trò", Unit.TEXT),
                    col("status", "Trạng thái", Unit.TEXT),
                    col("count", "Số lượng", Unit.COUNT)),
                statusRows),
            new Table(
                "workerVerification",
                "Thợ theo trạng thái xác minh và sẵn sàng (hiện tại)",
                List.of(
                    col("verification", "Xác minh", Unit.TEXT),
                    col("availability", "Sẵn sàng", Unit.TEXT),
                    col("count", "Số lượng", Unit.COUNT)),
                verificationRows));
    return new Report(
        "users",
        "Báo cáo người dùng",
        p.from(),
        p.to(),
        g.name(),
        metrics,
        series,
        tables,
        List.of(
            "Số liệu “Hiện tại” không phụ thuộc khoảng thời gian; các số liệu khác tính theo thời điểm phát sinh trong kỳ."));
  }

  // --- services
  // ------------------------------------------------------------------------------------

  /** Booking outcome counts of the cohort confirmed in a period. */
  record Outcomes(long confirmed, long completed, long cancelled, long terminated, long open) {
    long closed() {
      return completed + cancelled + terminated;
    }

    Double completionRate() {
      return percent(completed, closed());
    }

    Double cancellationRate() {
      return percent(cancelled, closed());
    }
  }

  Outcomes outcomes(ReportPeriod p, Filters f) {
    return db.sql(
            """
            SELECT COUNT(*),
              COALESCE(SUM(b.status = 'COMPLETED'),0), COALESCE(SUM(b.status = 'CANCELLED'),0),
              COALESCE(SUM(b.status = 'TERMINATED'),0),
              COALESCE(SUM(b.status NOT IN ('COMPLETED','CANCELLED','TERMINATED')),0)
            FROM bookings b JOIN service_requests r ON r.id = b.service_request_id
            WHERE b.confirmed_at >= :start AND b.confirmed_at < :end
            """
                + BOOKING_FILTER)
        .params(params(p, f))
        .query((rs, n) ->
            new Outcomes(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getLong(4), rs.getLong(5)))
        .single();
  }

  long requests(ReportPeriod p, Filters f) {
    return count(
        "SELECT COUNT(*) FROM service_requests r WHERE r.created_at >= :start AND r.created_at < :end"
            + REQUEST_FILTER,
        params(p, f));
  }

  Report services(ReportPeriod p, Granularity g, Filters f) {
    var prev = p.previous();
    long requests = requests(p, f);
    long requestsPrev = requests(prev, f);
    String converted =
        """
        SELECT COUNT(*) FROM service_requests r WHERE r.created_at >= :start AND r.created_at < :end
          AND EXISTS (SELECT 1 FROM bookings bk WHERE bk.service_request_id = r.id)
        """
            + REQUEST_FILTER;
    long conv = count(converted, params(p, f));
    long convPrev = count(converted, params(prev, f));
    var o = outcomes(p, f);
    var op = outcomes(prev, f);
    String firstQuote =
        """
        SELECT AVG(TIMESTAMPDIFF(SECOND, r.created_at, fq.first_at)) / 3600 FROM service_requests r
        JOIN (SELECT service_request_id, MIN(submitted_at) AS first_at FROM quotations GROUP BY service_request_id) fq
          ON fq.service_request_id = r.id
        WHERE r.created_at >= :start AND r.created_at < :end
        """
            + REQUEST_FILTER;
    String completion =
        """
        SELECT AVG(TIMESTAMPDIFF(SECOND, b.confirmed_at, b.closed_at)) / 3600
        FROM bookings b JOIN service_requests r ON r.id = b.service_request_id
        WHERE b.status = 'COMPLETED' AND b.confirmed_at >= :start AND b.confirmed_at < :end
        """
            + BOOKING_FILTER;
    String onSite =
        """
        SELECT AVG(TIMESTAMPDIFF(SECOND, b.started_at, b.completion_submitted_at)) / 3600
        FROM bookings b JOIN service_requests r ON r.id = b.service_request_id
        WHERE b.status = 'COMPLETED' AND b.started_at IS NOT NULL AND b.completion_submitted_at IS NOT NULL
          AND b.confirmed_at >= :start AND b.confirmed_at < :end
        """
            + BOOKING_FILTER;
    var metrics =
        List.of(
            Metric.of("requests", "Yêu cầu dịch vụ", Unit.COUNT, requests).compare(requestsPrev),
            Metric.of("bookings", "Lịch đã xác nhận", Unit.COUNT, o.confirmed())
                .compare(op.confirmed()),
            Metric.of(
                    "conversionRate", "Tỷ lệ yêu cầu → lịch", Unit.PERCENT, percent(conv, requests))
                .compare(percent(convPrev, requestsPrev))
                .note("Yêu cầu tạo trong kỳ đã có lịch ÷ yêu cầu tạo trong kỳ"),
            Metric.of("completed", "Lịch hoàn thành", Unit.COUNT, o.completed())
                .compare(op.completed()),
            Metric.of("completionRate", "Tỷ lệ hoàn thành", Unit.PERCENT, o.completionRate())
                .compare(op.completionRate())
                .note("Hoàn thành ÷ (hoàn thành + hủy + dừng) — lịch xác nhận trong kỳ"),
            Metric.of("cancellationRate", "Tỷ lệ hủy", Unit.PERCENT, o.cancellationRate())
                .compare(op.cancellationRate())
                .note("Hủy ÷ (hoàn thành + hủy + dừng)"),
            Metric.of("openBookings", "Lịch chưa kết thúc", Unit.COUNT, o.open())
                .note("Không tính vào mẫu số tỷ lệ"),
            Metric.of(
                    "avgFirstQuotationHours",
                    "TG đến báo giá đầu tiên (giờ)",
                    Unit.HOURS,
                    round1(avg(firstQuote, params(p, f))))
                .compare(round1(avg(firstQuote, params(prev, f)))),
            Metric.of(
                    "avgCompletionHours",
                    "TG xác nhận → hoàn tất (giờ)",
                    Unit.HOURS,
                    round1(avg(completion, params(p, f))))
                .compare(round1(avg(completion, params(prev, f)))),
            Metric.of(
                "avgOnSiteHours",
                "TG thi công tại chỗ (giờ)",
                Unit.HOURS,
                round1(avg(onSite, params(p, f)))));

    var labels = buckets(p, g);
    var series =
        List.of(
            new Series(
                "volume",
                "Yêu cầu và lịch dịch vụ",
                Unit.COUNT,
                labels,
                List.of(
                    new Line(
                        "requests",
                        "Yêu cầu",
                        bucketed(
                            labels,
                            grouped(
                                "SELECT "
                                    + bucket("r.created_at", g)
                                    + " AS k, COUNT(*) FROM service_requests r WHERE r.created_at >= :start AND r.created_at < :end"
                                    + REQUEST_FILTER
                                    + " GROUP BY k",
                                params(p, f)))),
                    new Line(
                        "bookings",
                        "Lịch xác nhận",
                        bucketed(
                            labels,
                            grouped(
                                "SELECT "
                                    + bucket("b.confirmed_at", g)
                                    + " AS k, COUNT(*) FROM bookings b JOIN service_requests r ON r.id = b.service_request_id WHERE b.confirmed_at >= :start AND b.confirmed_at < :end"
                                    + BOOKING_FILTER
                                    + " GROUP BY k",
                                params(p, f)))),
                    new Line(
                        "completed",
                        "Hoàn thành",
                        bucketed(
                            labels,
                            grouped(
                                "SELECT "
                                    + bucket("b.confirmed_at", g)
                                    + " AS k, COUNT(*) FROM bookings b JOIN service_requests r ON r.id = b.service_request_id WHERE b.status = 'COMPLETED' AND b.confirmed_at >= :start AND b.confirmed_at < :end"
                                    + BOOKING_FILTER
                                    + " GROUP BY k",
                                params(p, f)))))));

    var byCategory =
        db.sql(
                """
                SELECT c.name,
                  (SELECT COUNT(*) FROM service_requests r WHERE r.service_category_id = c.id
                     AND r.created_at >= :start AND r.created_at < :end
                     AND (:prov IS NULL OR r.province_code = :prov)) AS requests,
                  COUNT(b.id) AS bookings,
                  COALESCE(SUM(b.status = 'COMPLETED'),0) AS completed,
                  COALESCE(SUM(b.status = 'CANCELLED'),0) AS cancelled,
                  COALESCE(SUM(b.status IN ('COMPLETED','CANCELLED','TERMINATED')),0) AS closed
                FROM service_categories c
                LEFT JOIN service_requests r ON r.service_category_id = c.id
                  AND (:prov IS NULL OR r.province_code = :prov)
                LEFT JOIN bookings b ON b.service_request_id = r.id
                  AND b.confirmed_at >= :start AND b.confirmed_at < :end
                  AND (:bstatus IS NULL OR b.status = :bstatus)
                WHERE (:cat IS NULL OR c.id = :cat)
                GROUP BY c.id, c.name ORDER BY requests DESC, c.name
                """)
            .params(params(p, f))
            .query((rs, n) ->
                Arrays.<Object>asList(
                    rs.getString(1),
                    rs.getLong(2),
                    rs.getLong(3),
                    rs.getLong(4),
                    rs.getLong(5),
                    (percent(rs.getLong(4), rs.getLong(6)))))
            .list();
    var byProvince =
        db.sql(
                """
                SELECT COALESCE(r.province_name, '(không rõ)'), COUNT(*),
                  COALESCE(SUM(EXISTS (SELECT 1 FROM bookings bk WHERE bk.service_request_id = r.id)),0)
                FROM service_requests r WHERE r.created_at >= :start AND r.created_at < :end
                """
                    + REQUEST_FILTER
                    + " GROUP BY r.province_name ORDER BY COUNT(*) DESC LIMIT 100")
            .params(params(p, f))
            .query((rs, n) ->
                Arrays.<Object>asList(
                    rs.getString(1),
                    rs.getLong(2),
                    rs.getLong(3),
                    (percent(rs.getLong(3), rs.getLong(2)))))
            .list();
    long closed = o.cancelled() + o.terminated();
    var reasons =
        db.sql(
                """
                SELECT b.status, COALESCE(b.closure_reason, '(không rõ)'), COUNT(*)
                FROM bookings b JOIN service_requests r ON r.id = b.service_request_id
                WHERE b.status IN ('CANCELLED','TERMINATED') AND b.confirmed_at >= :start AND b.confirmed_at < :end
                """
                    + BOOKING_FILTER
                    + " GROUP BY b.status, b.closure_reason ORDER BY COUNT(*) DESC")
            .params(params(p, f))
            .query((rs, n) ->
                Arrays.<Object>asList(
                    rs.getString(1),
                    rs.getString(2),
                    attribution(rs.getString(2)),
                    rs.getLong(3),
                    (percent(rs.getLong(3), closed))))
            .list();
    var statuses =
        db.sql(
                """
                SELECT b.status, COUNT(*) FROM bookings b JOIN service_requests r ON r.id = b.service_request_id
                WHERE b.confirmed_at >= :start AND b.confirmed_at < :end
                """
                    + BOOKING_FILTER
                    + " GROUP BY b.status ORDER BY COUNT(*) DESC")
            .params(params(p, f))
            .query((rs, n) -> Arrays.<Object>asList(rs.getString(1), rs.getLong(2)))
            .list();
    var tables =
        List.of(
            new Table(
                "byCategory",
                "Nhu cầu theo danh mục",
                List.of(
                    col("category", "Danh mục", Unit.TEXT),
                    col("requests", "Yêu cầu", Unit.COUNT),
                    col("bookings", "Lịch", Unit.COUNT),
                    col("completed", "Hoàn thành", Unit.COUNT),
                    col("cancelled", "Đã hủy", Unit.COUNT),
                    col("completionRate", "Tỷ lệ hoàn thành", Unit.PERCENT)),
                byCategory),
            new Table(
                "byProvince",
                "Nhu cầu theo khu vực",
                List.of(
                    col("province", "Tỉnh/thành", Unit.TEXT),
                    col("requests", "Yêu cầu", Unit.COUNT),
                    col("converted", "Có lịch", Unit.COUNT),
                    col("conversionRate", "Tỷ lệ chuyển đổi", Unit.PERCENT)),
                byProvince),
            new Table(
                "closureReasons",
                "Lý do hủy / dừng dịch vụ",
                List.of(
                    col("status", "Kết quả", Unit.TEXT),
                    col("reason", "Lý do", Unit.TEXT),
                    col("attribution", "Phía gây ra", Unit.TEXT),
                    col("count", "Số lịch", Unit.COUNT),
                    col("share", "Tỷ trọng", Unit.PERCENT)),
                reasons),
            new Table(
                "bookingStatus",
                "Trạng thái hiện tại của lịch xác nhận trong kỳ",
                List.of(
                    col("status", "Trạng thái", Unit.TEXT), col("count", "Số lịch", Unit.COUNT)),
                statuses));
    return new Report(
        "services",
        "Báo cáo dịch vụ và lịch hẹn",
        p.from(),
        p.to(),
        g.name(),
        metrics,
        series,
        tables,
        List.of(
            "Tỷ lệ hoàn thành/hủy tính trên nhóm lịch được xác nhận trong kỳ, theo trạng thái hiện tại.",
            "Phía gây ra: CUSTOMER_* → khách hàng, WORKER_* → thợ, ADMIN_CANCELLED → quản trị viên, còn lại → khác."));
  }

  static String attribution(String reason) {
    if (reason == null) return "Khác";
    if (reason.startsWith("CUSTOMER_")) return "Khách hàng";
    if (reason.startsWith("WORKER_")) return "Thợ";
    if (reason.equals("ADMIN_CANCELLED")) return "Quản trị viên";
    return "Khác";
  }

  // --- workers
  // -------------------------------------------------------------------------------------

  Report workers(ReportPeriod p, Filters f) {
    var rows =
        db.sql(
                """
                SELECT wp.id, u.id AS user_id, u.full_name, u.status, wp.verification_status, wp.availability,
                  COUNT(b.id) AS bookings,
                  COALESCE(SUM(b.status = 'COMPLETED'),0) AS completed,
                  COALESCE(SUM(b.closure_reason IN ('WORKER_CANCELLED','WORKER_NO_SHOW')),0) AS worker_cancelled,
                  COALESCE(SUM(b.status = 'CANCELLED'),0) AS cancelled,
                  MAX(b.updated_at) AS last_activity
                FROM worker_profiles wp JOIN users u ON u.id = wp.user_id
                JOIN bookings b ON b.worker_profile_id = wp.id
                JOIN service_requests r ON r.id = b.service_request_id
                WHERE b.confirmed_at >= :start AND b.confirmed_at < :end
                """
                    + BOOKING_FILTER
                    + """
                     GROUP BY wp.id, u.id, u.full_name, u.status, wp.verification_status, wp.availability
                     ORDER BY completed DESC, bookings DESC, wp.id LIMIT 200
                    """)
            .params(params(p, f))
            .query((rs, n) -> {
              Map<String, Object> m = new LinkedHashMap<>();
              m.put("profileId", rs.getLong("id"));
              m.put("name", rs.getString("full_name"));
              m.put("accountStatus", rs.getString("status"));
              m.put("verification", rs.getString("verification_status"));
              m.put("availability", rs.getString("availability"));
              m.put("bookings", rs.getLong("bookings"));
              m.put("completed", rs.getLong("completed"));
              m.put("workerCancelled", rs.getLong("worker_cancelled"));
              m.put("cancelled", rs.getLong("cancelled"));
              var last = rs.getTimestamp("last_activity");
              m.put(
                  "lastActivity",
                  last == null ? null : last.toLocalDateTime().toLocalDate().toString());
              return m;
            })
            .list();
    Map<Long, double[]> ratings = new HashMap<>();
    Map<Long, Long> earnings = new HashMap<>();
    Map<Long, Long> disputes = new HashMap<>();
    var base = params(p, f);
    db.sql(
            """
            SELECT b.worker_profile_id, AVG(rv.rating), COUNT(*) FROM booking_reviews rv
            JOIN bookings b ON b.id = rv.booking_id JOIN service_requests r ON r.id = b.service_request_id
            WHERE rv.created_at >= :start AND rv.created_at < :end
            """
                + BOOKING_FILTER
                + " GROUP BY b.worker_profile_id")
        .params(base)
        .query((rs, n) -> ratings.put(rs.getLong(1), new double[] {rs.getDouble(2), rs.getLong(3)}))
        .list();
    db.sql(
            """
            SELECT b.worker_profile_id, COALESCE(SUM(i.total_amount - i.commission_amount),0)
            FROM booking_invoices i JOIN bookings b ON b.id = i.booking_id
            JOIN service_requests r ON r.id = b.service_request_id
            WHERE i.status = 'PAID' AND i.paid_at >= :start AND i.paid_at < :end
            """
                + BOOKING_FILTER
                + " GROUP BY b.worker_profile_id")
        .params(base)
        .query((rs, n) -> earnings.put(rs.getLong(1), rs.getLong(2)))
        .list();
    db.sql(
            """
            SELECT b.worker_profile_id, COUNT(*) FROM dispute_cases c JOIN bookings b ON b.id = c.booking_id
            JOIN service_requests r ON r.id = b.service_request_id
            WHERE c.created_at >= :start AND c.created_at < :end
            """
                + BOOKING_FILTER
                + " GROUP BY b.worker_profile_id")
        .params(base)
        .query((rs, n) -> disputes.put(rs.getLong(1), rs.getLong(2)))
        .list();
    List<List<Object>> table = new ArrayList<>();
    long totalCompleted = 0;
    long totalClosedForRate = 0;
    for (var m : rows) {
      long id = (long) m.get("profileId");
      long completed = (long) m.get("completed");
      long workerCancelled = (long) m.get("workerCancelled");
      totalCompleted += completed;
      totalClosedForRate += completed + workerCancelled;
      double[] r = ratings.get(id);
      List<Object> row = new ArrayList<>();
      row.add(m.get("name"));
      row.add(m.get("accountStatus"));
      row.add(m.get("verification"));
      row.add(m.get("availability"));
      row.add(m.get("bookings"));
      row.add(completed);
      row.add((percent(completed, completed + workerCancelled)));
      row.add(workerCancelled);
      row.add(r == null ? null : round2(r[0]));
      row.add(r == null ? 0L : (long) r[1]);
      row.add(earnings.getOrDefault(id, 0L));
      row.add(disputes.getOrDefault(id, 0L));
      row.add(m.get("lastActivity"));
      table.add(row);
    }
    Double avgRating =
        avg(
            """
            SELECT AVG(rv.rating) FROM booking_reviews rv JOIN bookings b ON b.id = rv.booking_id
            JOIN service_requests r ON r.id = b.service_request_id
            WHERE rv.created_at >= :start AND rv.created_at < :end
            """
                + BOOKING_FILTER,
            base);
    var metrics =
        List.of(
            Metric.of("activeWorkers", "Thợ có lịch trong kỳ", Unit.COUNT, (long) rows.size())
                .note(rows.size() >= 200 ? "Hiển thị 200 thợ đầu" : null),
            Metric.of("completed", "Lịch hoàn thành", Unit.COUNT, totalCompleted),
            Metric.of(
                    "workerCompletionRate",
                    "Tỷ lệ hoàn thành của thợ",
                    Unit.PERCENT,
                    percent(totalCompleted, totalClosedForRate))
                .note("Hoàn thành ÷ (hoàn thành + thợ hủy/vắng mặt)"),
            Metric.of("avgRating", "Điểm đánh giá TB", Unit.RATING, round2(avgRating)),
            Metric.of(
                "earnings",
                "Thu nhập thợ (hóa đơn đã thanh toán)",
                Unit.VND,
                earnings.values().stream().mapToLong(Long::longValue).sum()));
    return new Report(
        "workers",
        "Hiệu suất thợ",
        p.from(),
        p.to(),
        null,
        metrics,
        List.of(),
        List.of(
            new Table(
                "workers",
                "Hiệu suất theo thợ",
                List.of(
                    col("name", "Thợ", Unit.TEXT),
                    col("accountStatus", "Tài khoản", Unit.TEXT),
                    col("verification", "Xác minh", Unit.TEXT),
                    col("availability", "Sẵn sàng", Unit.TEXT),
                    col("bookings", "Lịch", Unit.COUNT),
                    col("completed", "Hoàn thành", Unit.COUNT),
                    col("completionRate", "Tỷ lệ hoàn thành", Unit.PERCENT),
                    col("workerCancelled", "Thợ hủy / vắng", Unit.COUNT),
                    col("rating", "Điểm TB", Unit.RATING),
                    col("reviews", "Số đánh giá", Unit.COUNT),
                    col("earnings", "Thu nhập", Unit.VND),
                    col("disputes", "Khiếu nại", Unit.COUNT),
                    col("lastActivity", "Hoạt động gần nhất", Unit.TEXT)),
                table)),
        List.of(
            "Lịch, hoàn thành, hủy: lịch xác nhận trong kỳ. Đánh giá: đánh giá gửi trong kỳ. Thu nhập: hóa đơn thanh toán trong kỳ (tổng − hoa hồng, trước hoàn tiền).",
            "Tỷ lệ hoàn thành của thợ chỉ tính các lần hủy/vắng mặt do thợ."));
  }

  // --- finance
  // -------------------------------------------------------------------------------------

  /** Period finance figures, from invoices, refunds and the ledger. */
  record Money(
      long gmv,
      long paidInvoices,
      long paidOnline,
      long paidCash,
      long commissionRecognized,
      long commissionReversed,
      long commissionDebtIncurred,
      long debtRepaid,
      long withdrawalFees,
      long workerEarnings,
      long deposits,
      long withdrawalsPaid,
      long withdrawalsRequested,
      long refunds) {

    long netCommission() {
      return commissionRecognized - commissionReversed;
    }

    long commissionCollected() {
      return netCommission() - commissionDebtIncurred + debtRepaid;
    }

    long platformRevenue() {
      return netCommission() + withdrawalFees;
    }
  }

  Money money(ReportPeriod p) {
    var range = range(p, Map.of());
    var invoices =
        db.sql(
                """
                SELECT COUNT(*), COALESCE(SUM(total_amount),0),
                  COALESCE(SUM(CASE WHEN payment_method = 'VNPAY' THEN total_amount END),0),
                  COALESCE(SUM(CASE WHEN payment_method = 'CASH' THEN total_amount END),0),
                  COALESCE(SUM(commission_amount),0), COALESCE(SUM(total_amount - commission_amount),0)
                FROM booking_invoices WHERE status = 'PAID' AND paid_at >= :start AND paid_at < :end
                """)
            .params(range)
            .query((rs, n) ->
                new long[] {
                  rs.getLong(1),
                  rs.getLong(2),
                  rs.getLong(3),
                  rs.getLong(4),
                  rs.getLong(5),
                  rs.getLong(6)
                })
            .single();
    long reversed =
        count(
            """
            SELECT COALESCE(SUM(commission_reversed),0) FROM refunds
            WHERE status = 'COMPLETED' AND completed_at >= :start AND completed_at < :end
            """,
            range);
    long refunds =
        count(
            """
            SELECT COALESCE(SUM(amount),0) FROM refunds
            WHERE status = 'COMPLETED' AND kind = 'CUSTOMER_REFUND' AND completed_at >= :start AND completed_at < :end
            """,
            range);
    long debtIncurred =
        count(
            """
            SELECT COALESCE(SUM(original_amount),0) FROM worker_debts
            WHERE kind = 'COMMISSION' AND created_at >= :start AND created_at < :end
            """,
            range);
    long debtRepaid =
        count(
            """
            SELECT COALESCE(SUM(lp.credit),0) FROM ledger_postings lp JOIN ledger_transactions lt ON lt.id = lp.transaction_id
            WHERE lp.account = 'WORKER_DEBT' AND lt.created_at >= :start AND lt.created_at < :end
            """,
            range);
    long fees =
        count(
            """
            SELECT COALESCE(SUM(lp.credit - lp.debit),0) FROM ledger_postings lp JOIN ledger_transactions lt ON lt.id = lp.transaction_id
            WHERE lp.account = 'PLATFORM_FEES' AND lt.created_at >= :start AND lt.created_at < :end
            """,
            range);
    long deposits =
        count(
            """
            SELECT COALESCE(SUM(amount),0) FROM wallet_deposits
            WHERE status = 'SUCCEEDED' AND completed_at >= :start AND completed_at < :end
            """,
            range);
    long withdrawalsPaid =
        count(
            """
            SELECT COALESCE(SUM(amount),0) FROM withdrawal_requests
            WHERE status = 'PAID' AND completed_at >= :start AND completed_at < :end
            """,
            range);
    long withdrawalsRequested =
        count(
            "SELECT COALESCE(SUM(amount),0) FROM withdrawal_requests WHERE requested_at >= :start AND requested_at < :end",
            range);
    return new Money(
        invoices[1],
        invoices[0],
        invoices[2],
        invoices[3],
        invoices[4],
        reversed,
        debtIncurred,
        debtRepaid,
        fees,
        invoices[5],
        deposits,
        withdrawalsPaid,
        withdrawalsRequested,
        refunds);
  }

  Report finance(ReportPeriod p, Granularity g) {
    var m = money(p);
    var pm = money(p.previous());
    long outstanding =
        count(
            "SELECT COALESCE(SUM(outstanding_amount),0) FROM worker_debts WHERE status = 'OPEN' AND kind = 'COMMISSION'",
            Map.of());
    long outstandingAll =
        count(
            "SELECT COALESCE(SUM(outstanding_amount),0) FROM worker_debts WHERE status = 'OPEN'",
            Map.of());
    long overdue =
        count(
            "SELECT COALESCE(SUM(outstanding_amount),0) FROM worker_debts WHERE status = 'OPEN' AND due_at < :now",
            Map.of("now", DatabaseUtc.write(clock.instant())));
    long pendingSettlement =
        count(
            "SELECT COALESCE(SUM(remaining_amount),0) FROM worker_earnings WHERE status IN ('PENDING','HELD')",
            Map.of());
    long depositBalance =
        count("SELECT COALESCE(SUM(deposit_balance),0) FROM worker_wallets", Map.of());
    var metrics =
        List.of(
            Metric.of("gmv", "GMV (tổng giá trị giao dịch)", Unit.VND, m.gmv())
                .compare(pm.gmv())
                .note("Tổng hóa đơn đã thanh toán trong kỳ, trước hoàn tiền"),
            Metric.of("paidInvoices", "Hóa đơn đã thanh toán", Unit.COUNT, m.paidInvoices())
                .compare(pm.paidInvoices()),
            Metric.of(
                    "commissionRecognized",
                    "Hoa hồng phát sinh",
                    Unit.VND,
                    m.commissionRecognized())
                .compare(pm.commissionRecognized()),
            Metric.of(
                    "commissionReversed",
                    "Hoa hồng hoàn lại (do hoàn tiền)",
                    Unit.VND,
                    m.commissionReversed())
                .compare(pm.commissionReversed()),
            Metric.of("netCommission", "Hoa hồng thuần", Unit.VND, m.netCommission())
                .compare(pm.netCommission())
                .note("Phát sinh − hoàn lại"),
            Metric.of("commissionCollected", "Hoa hồng đã thu", Unit.VND, m.commissionCollected())
                .compare(pm.commissionCollected())
                .note("Hoa hồng thuần − phần ghi nợ mới + nợ thợ đã trả trong kỳ"),
            Metric.of("withdrawalFees", "Phí rút tiền", Unit.VND, m.withdrawalFees())
                .compare(pm.withdrawalFees()),
            Metric.of("platformRevenue", "Doanh thu nền tảng", Unit.VND, m.platformRevenue())
                .compare(pm.platformRevenue())
                .note("Hoa hồng thuần + phí rút tiền; không gồm tiền ký quỹ"),
            Metric.of("workerEarnings", "Thu nhập của thợ", Unit.VND, m.workerEarnings())
                .compare(pm.workerEarnings())
                .note("Tổng hóa đơn − hoa hồng"),
            Metric.of(
                    "commissionDebtIncurred",
                    "Nợ hoa hồng phát sinh",
                    Unit.VND,
                    m.commissionDebtIncurred())
                .compare(pm.commissionDebtIncurred())
                .note("Thanh toán tiền mặt: thợ giữ tiền, nợ hoa hồng"),
            Metric.of("debtRepaid", "Nợ thợ đã trả", Unit.VND, m.debtRepaid())
                .compare(pm.debtRepaid()),
            Metric.of("outstandingCommission", "Nợ hoa hồng còn lại", Unit.VND, outstanding)
                .note("Hiện tại"),
            Metric.of("outstandingDebt", "Tổng nợ của thợ", Unit.VND, outstandingAll)
                .note("Hiện tại"),
            Metric.of("overdueDebt", "Nợ quá hạn", Unit.VND, overdue).note("Hiện tại"),
            Metric.of("deposits", "Tiền ký quỹ nạp vào", Unit.VND, m.deposits())
                .compare(pm.deposits())
                .note("Tiền của thợ, không phải doanh thu"),
            Metric.of("depositBalance", "Số dư ký quỹ", Unit.VND, depositBalance).note("Hiện tại"),
            Metric.of(
                    "withdrawalsRequested",
                    "Yêu cầu rút tiền (mô phỏng)",
                    Unit.VND,
                    m.withdrawalsRequested())
                .compare(pm.withdrawalsRequested()),
            Metric.of(
                    "withdrawalsPaid",
                    "Đã chi trả rút tiền (mô phỏng)",
                    Unit.VND,
                    m.withdrawalsPaid())
                .compare(pm.withdrawalsPaid()),
            Metric.of("refunds", "Hoàn tiền cho khách", Unit.VND, m.refunds())
                .compare(pm.refunds()),
            Metric.of("pendingSettlement", "Thu nhập chờ quyết toán", Unit.VND, pendingSettlement)
                .note("Hiện tại"));
    var labels = buckets(p, g);
    var range = range(p, Map.of());
    var series =
        List.of(
            new Series(
                "revenue",
                "GMV và hoa hồng",
                Unit.VND,
                labels,
                List.of(
                    new Line(
                        "gmv",
                        "GMV",
                        bucketed(
                            labels,
                            grouped(
                                "SELECT "
                                    + bucket("paid_at", g)
                                    + " AS k, SUM(total_amount) FROM booking_invoices WHERE status = 'PAID' AND paid_at >= :start AND paid_at < :end GROUP BY k",
                                range))),
                    new Line(
                        "commission",
                        "Hoa hồng phát sinh",
                        bucketed(
                            labels,
                            grouped(
                                "SELECT "
                                    + bucket("paid_at", g)
                                    + " AS k, SUM(commission_amount) FROM booking_invoices WHERE status = 'PAID' AND paid_at >= :start AND paid_at < :end GROUP BY k",
                                range))),
                    new Line(
                        "refunds",
                        "Hoàn tiền",
                        bucketed(
                            labels,
                            grouped(
                                "SELECT "
                                    + bucket("completed_at", g)
                                    + " AS k, SUM(amount) FROM refunds WHERE status = 'COMPLETED' AND kind = 'CUSTOMER_REFUND' AND completed_at >= :start AND completed_at < :end GROUP BY k",
                                range))))));
    var methods =
        List.<List<Object>>of(
            Arrays.<Object>asList(
                "VNPay (trực tuyến)", m.paidOnline(), (percent(m.paidOnline(), m.gmv()))),
            Arrays.<Object>asList("Tiền mặt", m.paidCash(), (percent(m.paidCash(), m.gmv()))));
    var withdrawals =
        db.sql(
                """
                SELECT status, COUNT(*), COALESCE(SUM(amount),0), COALESCE(SUM(fee),0) FROM withdrawal_requests
                WHERE requested_at >= :start AND requested_at < :end GROUP BY status ORDER BY status
                """)
            .params(range)
            .query((rs, n) ->
                Arrays.<Object>asList(rs.getString(1), rs.getLong(2), rs.getLong(3), rs.getLong(4)))
            .list();
    var refundRows =
        db.sql(
                """
                SELECT kind, method, status, COUNT(*), COALESCE(SUM(amount),0), COALESCE(SUM(commission_reversed),0)
                FROM refunds WHERE created_at >= :start AND created_at < :end
                GROUP BY kind, method, status ORDER BY kind, method, status
                """)
            .params(range)
            .query((rs, n) ->
                Arrays.<Object>asList(
                    rs.getString(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getLong(4),
                    rs.getLong(5),
                    rs.getLong(6)))
            .list();
    var tables =
        List.of(
            new Table(
                "paymentMethods",
                "GMV theo phương thức thanh toán",
                List.of(
                    col("method", "Phương thức", Unit.TEXT),
                    col("amount", "Số tiền", Unit.VND),
                    col("share", "Tỷ trọng", Unit.PERCENT)),
                methods),
            new Table(
                "withdrawals",
                "Yêu cầu rút tiền tạo trong kỳ",
                List.of(
                    col("status", "Trạng thái", Unit.TEXT),
                    col("count", "Số yêu cầu", Unit.COUNT),
                    col("amount", "Số tiền", Unit.VND),
                    col("fee", "Phí", Unit.VND)),
                withdrawals),
            new Table(
                "refunds",
                "Hoàn tiền tạo trong kỳ",
                List.of(
                    col("kind", "Loại", Unit.TEXT),
                    col("method", "Phương thức", Unit.TEXT),
                    col("status", "Trạng thái", Unit.TEXT),
                    col("count", "Số lượng", Unit.COUNT),
                    col("amount", "Số tiền", Unit.VND),
                    col("commissionReversed", "Hoa hồng hoàn lại", Unit.VND)),
                refundRows));
    return new Report(
        "finance",
        "Báo cáo tài chính",
        p.from(),
        p.to(),
        g.name(),
        metrics,
        series,
        tables,
        List.of(
            "GMV, hoa hồng, thu nhập thợ, ký quỹ và rút tiền là các chỉ số riêng biệt; không cộng dồn với nhau.",
            "Tiền ký quỹ là tiền của thợ, không tính vào doanh thu. Rút tiền là mô phỏng (không chuyển khoản thật).",
            "Số liệu lấy từ hóa đơn, hoàn tiền và sổ cái tài chính (Phase 11)."));
  }

  // --- quality
  // -------------------------------------------------------------------------------------

  Report quality(ReportPeriod p, Granularity g, Filters f) {
    var base = params(p, f);
    var prevBase = params(p.previous(), f);
    String reviewsFrom =
        """
        FROM booking_reviews rv JOIN bookings b ON b.id = rv.booking_id
        JOIN service_requests r ON r.id = b.service_request_id
        WHERE rv.created_at >= :start AND rv.created_at < :end
        """
            + BOOKING_FILTER;
    long reviews = count("SELECT COUNT(*) " + reviewsFrom, base);
    long satisfied = count("SELECT COUNT(*) " + reviewsFrom + " AND rv.rating >= 4", base);
    long reviewsPrev = count("SELECT COUNT(*) " + reviewsFrom, prevBase);
    long satisfiedPrev = count("SELECT COUNT(*) " + reviewsFrom + " AND rv.rating >= 4", prevBase);
    String casesFrom =
        """
        FROM dispute_cases c JOIN bookings b ON b.id = c.booking_id JOIN service_requests r ON r.id = b.service_request_id
        WHERE c.created_at >= :start AND c.created_at < :end
        """
            + BOOKING_FILTER;
    long cases = count("SELECT COUNT(*) " + casesFrom, base);
    long casesPrev = count("SELECT COUNT(*) " + casesFrom, prevBase);
    long disputedBookings = count("SELECT COUNT(DISTINCT c.booking_id) " + casesFrom, base);
    long confirmed = outcomes(p, f).confirmed();
    long confirmedPrev = outcomes(p.previous(), f).confirmed();
    long disputedPrev = count("SELECT COUNT(DISTINCT c.booking_id) " + casesFrom, prevBase);
    String resolution =
        """
        SELECT AVG(TIMESTAMPDIFF(SECOND, c.created_at, c.resolved_at)) / 3600
        FROM dispute_cases c JOIN bookings b ON b.id = c.booking_id JOIN service_requests r ON r.id = b.service_request_id
        WHERE c.resolved_at >= :start AND c.resolved_at < :end
        """
            + BOOKING_FILTER;
    var range = range(p, Map.of());
    long reports =
        count(
            "SELECT COUNT(*) FROM review_reports WHERE created_at >= :start AND created_at < :end",
            range);
    long openReports =
        count("SELECT COUNT(*) FROM review_reports WHERE resolved_event IS NULL", Map.of());
    var metrics =
        List.of(
            Metric.of("reviews", "Đánh giá mới", Unit.COUNT, reviews).compare(reviewsPrev),
            Metric.of(
                    "avgRating",
                    "Điểm đánh giá TB",
                    Unit.RATING,
                    round2(avg("SELECT AVG(rv.rating) " + reviewsFrom, base)))
                .compare(round2(avg("SELECT AVG(rv.rating) " + reviewsFrom, prevBase))),
            Metric.of(
                    "satisfaction",
                    "Tỷ lệ hài lòng (4–5★)",
                    Unit.PERCENT,
                    percent(satisfied, reviews))
                .compare(percent(satisfiedPrev, reviewsPrev)),
            Metric.of("disputes", "Khiếu nại mới", Unit.COUNT, cases).compare(casesPrev),
            Metric.of(
                    "disputeRate",
                    "Tỷ lệ lịch bị khiếu nại",
                    Unit.PERCENT,
                    percent(disputedBookings, confirmed))
                .compare(percent(disputedPrev, confirmedPrev))
                .note("Số lịch có khiếu nại mở trong kỳ ÷ lịch xác nhận trong kỳ"),
            Metric.of(
                    "avgResolutionHours",
                    "TG giải quyết khiếu nại TB (giờ)",
                    Unit.HOURS,
                    round1(avg(resolution, base)))
                .compare(round1(avg(resolution, prevBase))),
            Metric.of(
                    "activeDisputes",
                    "Khiếu nại đang xử lý",
                    Unit.COUNT,
                    count(
                        "SELECT COUNT(*) FROM dispute_cases WHERE status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')",
                        Map.of()))
                .note("Hiện tại"),
            Metric.of("reviewReports", "Báo cáo đánh giá mới", Unit.COUNT, reports),
            Metric.of("openReviewReports", "Báo cáo chờ kiểm duyệt", Unit.COUNT, openReports)
                .note("Hiện tại"));
    var distribution =
        db.sql("SELECT rv.rating, COUNT(*) " + reviewsFrom + " GROUP BY rv.rating")
            .params(base)
            .query((rs, n) -> Map.entry(rs.getInt(1), rs.getLong(2)))
            .list();
    Map<Integer, Long> stars = new HashMap<>();
    distribution.forEach(e -> stars.put(e.getKey(), e.getValue()));
    List<List<Object>> ratingRows = new ArrayList<>();
    for (int s = 5; s >= 1; s--) {
      long c = stars.getOrDefault(s, 0L);
      ratingRows.add(Arrays.<Object>asList(s + "★", c, (percent(c, reviews))));
    }
    var categories =
        db.sql(
                "SELECT c.category, COUNT(*), COALESCE(SUM(c.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')),0), "
                    + "COALESCE(SUM(c.outcome = 'UPHELD'),0), COALESCE(SUM(c.outcome = 'PARTIALLY_UPHELD'),0), "
                    + "COALESCE(SUM(c.outcome = 'DISMISSED'),0) "
                    + casesFrom
                    + " GROUP BY c.category ORDER BY COUNT(*) DESC")
            .params(base)
            .query((rs, n) ->
                Arrays.<Object>asList(
                    rs.getString(1),
                    rs.getLong(2),
                    (percent(rs.getLong(2), cases)),
                    rs.getLong(3),
                    rs.getLong(4),
                    rs.getLong(5),
                    rs.getLong(6)))
            .list();
    var moderation =
        db.sql(
                """
                SELECT action, target, COUNT(*) FROM review_events
                WHERE action IN ('HIDE','RESTORE','DISMISS') AND created_at >= :start AND created_at < :end
                GROUP BY action, target ORDER BY action, target
                """)
            .params(range)
            .query(
                (rs, n) -> Arrays.<Object>asList(rs.getString(1), rs.getString(2), rs.getLong(3)))
            .list();
    var labels = buckets(p, g);
    var series =
        List.of(
            new Series(
                "quality",
                "Đánh giá và khiếu nại",
                Unit.COUNT,
                labels,
                List.of(
                    new Line(
                        "reviews",
                        "Đánh giá",
                        bucketed(
                            labels,
                            grouped(
                                "SELECT "
                                    + bucket("rv.created_at", g)
                                    + " AS k, COUNT(*) "
                                    + reviewsFrom
                                    + " GROUP BY k",
                                base))),
                    new Line(
                        "disputes",
                        "Khiếu nại",
                        bucketed(
                            labels,
                            grouped(
                                "SELECT "
                                    + bucket("c.created_at", g)
                                    + " AS k, COUNT(*) "
                                    + casesFrom
                                    + " GROUP BY k",
                                base))))));
    var tables =
        List.of(
            new Table(
                "ratings",
                "Phân bố điểm đánh giá",
                List.of(
                    col("stars", "Số sao", Unit.TEXT),
                    col("count", "Số đánh giá", Unit.COUNT),
                    col("share", "Tỷ trọng", Unit.PERCENT)),
                ratingRows),
            new Table(
                "disputeCategories",
                "Khiếu nại theo loại",
                List.of(
                    col("category", "Loại", Unit.TEXT),
                    col("count", "Số hồ sơ", Unit.COUNT),
                    col("share", "Tỷ trọng", Unit.PERCENT),
                    col("active", "Đang xử lý", Unit.COUNT),
                    col("upheld", "Chấp nhận", Unit.COUNT),
                    col("partial", "Chấp nhận một phần", Unit.COUNT),
                    col("dismissed", "Bác bỏ", Unit.COUNT)),
                categories),
            new Table(
                "moderation",
                "Kiểm duyệt đánh giá trong kỳ",
                List.of(
                    col("action", "Thao tác", Unit.TEXT),
                    col("target", "Đối tượng", Unit.TEXT),
                    col("count", "Số lần", Unit.COUNT)),
                moderation));
    return new Report(
        "quality",
        "Chất lượng dịch vụ",
        p.from(),
        p.to(),
        g.name(),
        metrics,
        series,
        tables,
        List.of(
            "Khiếu nại gồm hồ sơ do khách hàng/thợ mở và các tranh chấp cũ được liên kết tự động.",
            "Thời gian giải quyết: từ lúc mở hồ sơ đến khi có kết luận, với hồ sơ có kết luận trong kỳ."));
  }

  // --- helpers
  // -------------------------------------------------------------------------------------

  static String bucket(String column, Granularity g) {
    return "DATE_FORMAT(CONVERT_TZ(" + column + ", '+00:00', '+07:00'), '" + g.sqlFormat() + "')";
  }

  /** All bucket labels of the period, so empty buckets are shown as zero. */
  static List<String> buckets(ReportPeriod p, Granularity g) {
    List<String> labels = new ArrayList<>();
    LocalDate cursor =
        switch (g) {
          case DAY -> p.from();
          case MONTH -> p.from().withDayOfMonth(1);
          case YEAR -> p.from().withDayOfYear(1);
        };
    var format =
        switch (g) {
          case DAY -> DateTimeFormatter.ofPattern("yyyy-MM-dd");
          case MONTH -> DateTimeFormatter.ofPattern("yyyy-MM");
          case YEAR -> DateTimeFormatter.ofPattern("yyyy");
        };
    while (!cursor.isAfter(p.to()) && labels.size() < 1200) {
      labels.add(cursor.format(format));
      cursor =
          switch (g) {
            case DAY -> cursor.plusDays(1);
            case MONTH -> cursor.plusMonths(1);
            case YEAR -> cursor.plusYears(1);
          };
    }
    return labels;
  }

  static List<Number> bucketed(List<String> labels, Map<String, Long> values) {
    return labels.stream().map(l -> (Number) values.getOrDefault(l, 0L)).toList();
  }

  Map<String, Long> bucketCounts(
      String table, String column, Granularity g, ReportPeriod p, String extra) {
    return grouped(
        "SELECT "
            + bucket(column, g)
            + " AS k, COUNT(*) FROM "
            + table
            + " WHERE "
            + column
            + " >= :start AND "
            + column
            + " < :end"
            + extra
            + " GROUP BY k",
        range(p, Map.of()));
  }

  Map<String, Long> grouped(String sql, Map<String, ?> params) {
    Map<String, Long> out = new HashMap<>();
    db.sql(sql).params(params).query((rs, n) -> out.put(rs.getString(1), rs.getLong(2))).list();
    return out;
  }

  long count(String sql, Map<String, ?> params) {
    Long value = db.sql(sql).params(params).query(Long.class).single();
    return value == null ? 0 : value;
  }

  Double avg(String sql, Map<String, ?> params) {
    double value =
        db.sql(sql)
            .params(params)
            .query((rs, n) -> {
              Object v = rs.getObject(1);
              return v == null ? Double.NaN : ((Number) v).doubleValue();
            })
            .single();
    return Double.isNaN(value) ? null : value;
  }

  static Map<String, Object> range(ReportPeriod p, Map<String, ?> extra) {
    Map<String, Object> m = new HashMap<>(extra);
    m.put("start", DatabaseUtc.write(p.start()));
    m.put("end", DatabaseUtc.write(p.end()));
    return m;
  }

  static Map<String, Object> params(ReportPeriod p, Filters f) {
    Map<String, Object> m = range(p, Map.of());
    m.put("cat", f.categoryId());
    m.put("prov", f.province());
    m.put("bstatus", f.bookingStatus());
    return m;
  }
}
