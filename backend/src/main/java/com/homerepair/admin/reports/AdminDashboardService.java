package com.homerepair.admin.reports;

import static com.homerepair.admin.reports.ReportModel.round2;

import com.homerepair.admin.reports.AdminReportService.Filters;
import com.homerepair.admin.reports.ReportModel.Line;
import com.homerepair.admin.reports.ReportModel.Metric;
import com.homerepair.admin.reports.ReportModel.Series;
import com.homerepair.admin.reports.ReportModel.Unit;
import com.homerepair.admin.support.ReportPeriod;
import com.homerepair.common.persistence.DatabaseUtc;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The administration overview: period KPIs with comparison, trends, distributions and tasks. */
@Service
@Transactional(readOnly = true)
public class AdminDashboardService {

  public record Slice(String key, String label, long count) {}

  public record Activity(String type, String title, String detail, Instant at, String link) {}

  public record Task(String key, String label, long count, String link, boolean urgent) {}

  public record Dashboard(
      java.time.LocalDate from,
      java.time.LocalDate to,
      java.time.LocalDate previousFrom,
      java.time.LocalDate previousTo,
      List<Metric> kpis,
      List<Metric> snapshot,
      Series trend,
      List<Slice> categories,
      List<Slice> bookingStatuses,
      List<Task> tasks,
      List<Activity> activity) {}

  private final AdminReportService reports;
  private final JdbcClient db;
  private final Clock clock;

  public AdminDashboardService(AdminReportService reports, JdbcClient db, Clock clock) {
    this.reports = reports;
    this.db = db;
    this.clock = clock;
  }

  public Dashboard dashboard(ReportPeriod p) {
    var prev = p.previous();
    var f = Filters.NONE;
    String newUsers =
        "SELECT COUNT(*) FROM users WHERE role = :role AND created_at >= :start AND created_at < :end";
    var o = reports.outcomes(p, f);
    var op = reports.outcomes(prev, f);
    var money = reports.money(p);
    var moneyPrev = reports.money(prev);
    String rating =
        "SELECT AVG(rating) FROM booking_reviews WHERE created_at >= :start AND created_at < :end";
    String cases =
        "SELECT COUNT(*) FROM dispute_cases WHERE created_at >= :start AND created_at < :end";
    var kpis =
        List.of(
            Metric.of(
                    "newCustomers",
                    "Khách hàng mới",
                    Unit.COUNT,
                    reports.count(
                        newUsers, AdminReportService.range(p, Map.of("role", "CUSTOMER"))))
                .compare(
                    reports.count(
                        newUsers, AdminReportService.range(prev, Map.of("role", "CUSTOMER")))),
            Metric.of(
                    "newWorkers",
                    "Thợ mới đăng ký",
                    Unit.COUNT,
                    reports.count(newUsers, AdminReportService.range(p, Map.of("role", "WORKER"))))
                .compare(
                    reports.count(
                        newUsers, AdminReportService.range(prev, Map.of("role", "WORKER")))),
            Metric.of("requests", "Yêu cầu dịch vụ", Unit.COUNT, reports.requests(p, f))
                .compare(reports.requests(prev, f)),
            Metric.of("bookings", "Lịch đã xác nhận", Unit.COUNT, o.confirmed())
                .compare(op.confirmed()),
            Metric.of("completionRate", "Tỷ lệ hoàn thành", Unit.PERCENT, o.completionRate())
                .compare(op.completionRate()),
            Metric.of("cancellationRate", "Tỷ lệ hủy", Unit.PERCENT, o.cancellationRate())
                .compare(op.cancellationRate()),
            Metric.of("gmv", "GMV", Unit.VND, money.gmv()).compare(moneyPrev.gmv()),
            Metric.of("netCommission", "Doanh thu hoa hồng", Unit.VND, money.netCommission())
                .compare(moneyPrev.netCommission()),
            Metric.of(
                    "avgRating",
                    "Điểm đánh giá TB",
                    Unit.RATING,
                    round2(reports.avg(rating, AdminReportService.range(p, Map.of()))))
                .compare(round2(reports.avg(rating, AdminReportService.range(prev, Map.of())))),
            Metric.of(
                    "newDisputes",
                    "Khiếu nại mới",
                    Unit.COUNT,
                    reports.count(cases, AdminReportService.range(p, Map.of())))
                .compare(reports.count(cases, AdminReportService.range(prev, Map.of()))));

    Instant now = clock.instant();
    var snapshot =
        List.of(
            Metric.of(
                "totalCustomers",
                "Tổng khách hàng",
                Unit.COUNT,
                count("SELECT COUNT(*) FROM users WHERE role = 'CUSTOMER'")),
            Metric.of(
                "totalWorkers",
                "Tổng thợ",
                Unit.COUNT,
                count("SELECT COUNT(*) FROM users WHERE role = 'WORKER'")),
            Metric.of(
                "verifiedWorkers",
                "Thợ đã xác minh",
                Unit.COUNT,
                count(
                    "SELECT COUNT(*) FROM worker_profiles WHERE verification_status = 'APPROVED'")),
            Metric.of(
                "pendingVerifications",
                "Hồ sơ chờ duyệt",
                Unit.COUNT,
                count(
                    "SELECT COUNT(*) FROM worker_verification_applications WHERE status = 'PENDING'")),
            Metric.of(
                "outstandingCommission",
                "Nợ hoa hồng chưa thu",
                Unit.VND,
                count(
                    "SELECT COALESCE(SUM(outstanding_amount),0) FROM worker_debts WHERE status = 'OPEN' AND kind = 'COMMISSION'")),
            Metric.of(
                "overdueDebt",
                "Nợ quá hạn",
                Unit.VND,
                reports.count(
                    "SELECT COALESCE(SUM(outstanding_amount),0) FROM worker_debts WHERE status = 'OPEN' AND due_at < :now",
                    Map.of("now", DatabaseUtc.write(now)))),
            Metric.of(
                "activeDisputes",
                "Khiếu nại đang xử lý",
                Unit.COUNT,
                count(
                    "SELECT COUNT(*) FROM dispute_cases WHERE status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')")));

    var g = p.defaultGranularity();
    var labels = AdminReportService.buckets(p, g);
    var range = AdminReportService.range(p, Map.of());
    var trend =
        new Series(
            "trend",
            "Xu hướng",
            Unit.COUNT,
            labels,
            List.of(
                new Line(
                    "requests",
                    "Yêu cầu",
                    AdminReportService.bucketed(
                        labels, reports.bucketCounts("service_requests", "created_at", g, p, ""))),
                new Line(
                    "bookings",
                    "Lịch xác nhận",
                    AdminReportService.bucketed(
                        labels, reports.bucketCounts("bookings", "confirmed_at", g, p, ""))),
                new Line(
                    "gmv",
                    "GMV (VND)",
                    AdminReportService.bucketed(
                        labels,
                        reports.grouped(
                            "SELECT "
                                + AdminReportService.bucket("paid_at", g)
                                + " AS k, SUM(total_amount) FROM booking_invoices WHERE status = 'PAID' AND paid_at >= :start AND paid_at < :end GROUP BY k",
                            range)))));

    var categories =
        db.sql(
                """
                SELECT c.id, c.name, COUNT(r.id) FROM service_categories c
                LEFT JOIN service_requests r ON r.service_category_id = c.id
                  AND r.created_at >= :start AND r.created_at < :end
                GROUP BY c.id, c.name HAVING COUNT(r.id) > 0 ORDER BY COUNT(r.id) DESC
                """)
            .params(range)
            .query(
                (rs, n) -> new Slice(String.valueOf(rs.getLong(1)), rs.getString(2), rs.getLong(3)))
            .list();
    var statuses =
        db.sql(
                """
                SELECT status, COUNT(*) FROM bookings WHERE confirmed_at >= :start AND confirmed_at < :end
                GROUP BY status ORDER BY COUNT(*) DESC
                """)
            .params(range)
            .query((rs, n) -> new Slice(rs.getString(1), rs.getString(1), rs.getLong(2)))
            .list();
    return new Dashboard(
        p.from(),
        p.to(),
        prev.from(),
        prev.to(),
        kpis,
        snapshot,
        trend,
        categories,
        statuses,
        tasks(now),
        activity());
  }

  /** Work waiting for an administrator, with the page that handles it. */
  public List<Task> tasks(Instant now) {
    var at = Map.<String, Object>of("now", DatabaseUtc.write(now));
    List<Task> tasks = new ArrayList<>();
    tasks.add(
        new Task(
            "overdueConfirmation",
            "Chờ nghiệm thu từ 48 giờ",
            reports.count(
                "SELECT COUNT(*) FROM bookings WHERE status='AWAITING_CONFIRMATION' AND completion_submitted_at <= DATE_SUB(:now, INTERVAL 48 HOUR)",
                at),
            "/admin/bookings?status=OVERDUE_CONFIRMATION",
            true));
    tasks.add(
        new Task(
            "verifications",
            "Hồ sơ thợ chờ duyệt",
            count("SELECT COUNT(*) FROM worker_verification_applications WHERE status = 'PENDING'"),
            "/admin/worker-verifications",
            false));
    tasks.add(
        new Task(
            "disputes",
            "Khiếu nại chưa giải quyết",
            count(
                "SELECT COUNT(*) FROM dispute_cases WHERE status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')"),
            "/admin/disputes",
            true));
    tasks.add(
        new Task(
            "evidenceOverdue",
            "Khiếu nại quá hạn bổ sung bằng chứng",
            reports.count(
                "SELECT COUNT(*) FROM dispute_cases WHERE status = 'AWAITING_EVIDENCE' AND evidence_due_at < :now",
                at),
            "/admin/disputes?status=AWAITING_EVIDENCE",
            true));
    tasks.add(
        new Task(
            "withdrawals",
            "Yêu cầu rút tiền chờ xử lý",
            count(
                "SELECT COUNT(*) FROM withdrawal_requests WHERE status IN ('REQUESTED','APPROVED','UNCERTAIN')"),
            "/admin/finance/withdrawals",
            false));
    tasks.add(
        new Task(
            "reviewReports",
            "Đánh giá bị báo cáo",
            count(
                "SELECT COUNT(DISTINCT review_id) FROM review_reports WHERE resolved_event IS NULL"),
            "/admin/reviews",
            false));
    tasks.add(
        new Task(
            "overdueDebts",
            "Khoản nợ quá hạn của thợ",
            reports.count(
                "SELECT COUNT(*) FROM worker_debts WHERE status = 'OPEN' AND due_at < :now", at),
            "/admin/finance/debts",
            true));
    tasks.add(
        new Task(
            "reconciliation",
            "Giao dịch cần đối soát",
            reports.count(
                """
                SELECT COUNT(*) FROM payment_transactions
                WHERE status IN ('EXPIRED','MISMATCHED') OR (status = 'PENDING' AND expires_at < :now) OR excess_amount > 0
                """,
                at),
            "/admin/finance/reconciliation",
            false));
    tasks.add(
        new Task(
            "cash",
            "Thanh toán tiền mặt cần xác nhận",
            count(
                "SELECT COUNT(*) FROM cash_payments WHERE status = 'MISMATCH' OR (status = 'AWAITING' AND escalated_at IS NOT NULL)"),
            "/admin/finance/payments",
            false));
    tasks.add(
        new Task(
            "refunds",
            "Hoàn tiền đang chờ",
            count(
                "SELECT COUNT(*) FROM refunds WHERE status IN ('PENDING','PROCESSING','AWAITING_CONFIRMATION','FAILED')"),
            "/admin/finance/refunds",
            false));
    tasks.add(
        new Task(
            "bankAccounts",
            "Tài khoản ngân hàng chờ xác minh",
            count("SELECT COUNT(*) FROM worker_bank_accounts WHERE status = 'PENDING'"),
            "/admin/finance/withdrawals",
            false));
    return tasks;
  }

  private List<Activity> activity() {
    List<Activity> items = new ArrayList<>();
    db.sql(
            "SELECT id, full_name, role, created_at FROM users WHERE role IN ('CUSTOMER','WORKER') ORDER BY created_at DESC LIMIT 6")
        .query((rs, n) ->
            items.add(
                new Activity(
                    "USER",
                    (rs.getString(3).equals("WORKER") ? "Thợ mới đăng ký: " : "Khách hàng mới: ")
                        + rs.getString(2),
                    null,
                    at(rs),
                    "/admin/users/" + rs.getLong(1))))
        .list();
    db.sql(
            "SELECT id, title, status, created_at FROM service_requests ORDER BY created_at DESC LIMIT 6")
        .query((rs, n) ->
            items.add(
                new Activity(
                    "REQUEST",
                    "Yêu cầu dịch vụ: " + rs.getString(2),
                    rs.getString(3),
                    at(rs),
                    "/admin/service-requests/" + rs.getLong(1))))
        .list();
    db.sql(
            "SELECT b.id, r.title, b.status, b.confirmed_at FROM bookings b JOIN service_requests r ON r.id = b.service_request_id ORDER BY b.confirmed_at DESC LIMIT 6")
        .query((rs, n) ->
            items.add(
                new Activity(
                    "BOOKING",
                    "Lịch dịch vụ #" + rs.getLong(1) + ": " + rs.getString(2),
                    rs.getString(3),
                    at(rs),
                    "/admin/bookings/" + rs.getLong(1))))
        .list();
    db.sql(
            "SELECT id, category, status, created_at FROM dispute_cases ORDER BY created_at DESC LIMIT 6")
        .query((rs, n) ->
            items.add(
                new Activity(
                    "DISPUTE",
                    "Khiếu nại #" + rs.getLong(1),
                    rs.getString(2) + " · " + rs.getString(3),
                    at(rs),
                    "/admin/disputes/" + rs.getLong(1))))
        .list();
    db.sql(
            "SELECT a.id, a.action, u.full_name, a.created_at FROM admin_audit_logs a LEFT JOIN users u ON u.id = a.admin_id ORDER BY a.id DESC LIMIT 6")
        .query((rs, n) ->
            items.add(
                new Activity(
                    "ADMIN",
                    "Thao tác quản trị: " + rs.getString(2),
                    rs.getString(3),
                    at(rs),
                    "/admin/audit-logs")))
        .list();
    return items.stream()
        .filter(a -> a.at() != null)
        .sorted(Comparator.comparing(Activity::at).reversed())
        .limit(15)
        .toList();
  }

  private long count(String sql) {
    return reports.count(sql, Map.of());
  }

  private static Instant at(java.sql.ResultSet rs) throws java.sql.SQLException {
    var value = rs.getObject(4, java.time.LocalDateTime.class);
    return value == null ? null : value.toInstant(java.time.ZoneOffset.UTC);
  }
}
