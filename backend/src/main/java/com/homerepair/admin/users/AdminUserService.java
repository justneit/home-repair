package com.homerepair.admin.users;

import com.homerepair.audit.AdminAudit;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.common.response.PageResponse;
import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Centralized customer and worker account management.
 *
 * <p>Account status, worker verification, worker availability and financial restrictions are
 * independent: suspending an account changes only {@code users.status} (and ends its sessions);
 * verification decisions stay in the verification workflow and wallets keep their own status.
 * Accounts are never deleted, passwords are never exposed and roles cannot be changed here.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class AdminUserService {

  /** Booking statuses that still need work, payment or a decision. */
  public static final Set<String> ACTIVE_BOOKING_STATUSES =
      Set.of(
          "CONFIRMED",
          "ON_THE_WAY",
          "ARRIVED",
          "IN_PROGRESS",
          "AWAITING_CONFIRMATION",
          "AWAITING_PAYMENT",
          "DISPUTED");

  private static final String ACTIVE_BOOKINGS_SQL =
      "('CONFIRMED','ON_THE_WAY','ARRIVED','IN_PROGRESS','AWAITING_CONFIRMATION','AWAITING_PAYMENT','DISPUTED')";

  public record UserRow(
      long id,
      String fullName,
      String email,
      String phoneNumber,
      String role,
      String status,
      Instant createdAt,
      Long workerProfileId,
      String verificationStatus,
      String availability,
      Double averageRating,
      long reviewCount,
      long debt,
      long activeBookings,
      long openCases,
      long warnings) {}

  public record AccountAction(
      long id, String action, String reason, String adminName, Long disputeCaseId, Instant at) {}

  public record Activity(
      long serviceRequests,
      long openServiceRequests,
      long bookings,
      long completedBookings,
      long cancelledBookings,
      long disputes,
      Instant lastSignInAt) {}

  public record WalletBrief(
      long walletId,
      String status,
      long available,
      long pending,
      long deposit,
      long locked,
      long debt,
      long reserved,
      long overdueDebt) {}

  public record WorkerInfo(
      long profileId,
      String verificationStatus,
      String availability,
      Long currentApplicationId,
      Long approvedApplicationId,
      Instant approvedAt,
      Double averageRating,
      long reviewCount,
      long completedBookings,
      Double completionRate,
      WalletBrief wallet) {}

  public record BookingBrief(
      long id,
      long requestId,
      String title,
      String status,
      String paymentStatus,
      String counterpart,
      Long amount,
      Instant confirmedAt) {}

  public record RequestBrief(
      long id, String title, String category, String status, String province, Instant createdAt) {}

  public record CaseBrief(
      long id, long bookingId, String category, String status, String openedByRole, Instant at) {}

  public record UserDetail(
      UserRow account,
      boolean googleLinked,
      Activity activity,
      WorkerInfo worker,
      List<AccountAction> actions,
      List<BookingBrief> activeBookings,
      List<BookingBrief> recentBookings,
      List<RequestBrief> recentRequests,
      List<CaseBrief> disputes) {}

  /** Mandatory written reason of a sanction or restoration. */
  public record Decision(String reason, Long disputeCaseId) {}

  private final JdbcClient db;
  private final AdminAudit audit;
  private final NotificationService notifications;
  private final Clock clock;

  public AdminUserService(
      JdbcClient db, AdminAudit audit, NotificationService notifications, Clock clock) {
    this.db = db;
    this.audit = audit;
    this.notifications = notifications;
    this.clock = clock;
  }

  // --- reads -------------------------------------------------------------------------------------

  private static final String ROW_SELECT =
      """
      SELECT u.id, u.full_name, u.email, u.phone_number, u.role, u.status, u.created_at,
        p.id AS profile_id, p.verification_status, p.availability,
        (SELECT ROUND(AVG(r.rating), 2) FROM booking_reviews r JOIN bookings b ON b.id = r.booking_id
          WHERE b.worker_profile_id = p.id AND r.hidden = FALSE) AS avg_rating,
        (SELECT COUNT(*) FROM booking_reviews r JOIN bookings b ON b.id = r.booking_id
          WHERE b.worker_profile_id = p.id AND r.hidden = FALSE) AS review_count,
        COALESCE(w.debt_balance, 0) AS debt,
        (SELECT COUNT(*) FROM bookings b WHERE (b.customer_id = u.id OR b.worker_profile_id = p.id)
          AND b.status IN %s) AS active_bookings,
        (SELECT COUNT(*) FROM dispute_cases c WHERE (c.customer_id = u.id OR c.worker_user_id = u.id)
          AND c.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')) AS open_cases,
        (SELECT COUNT(*) FROM user_account_actions a WHERE a.user_id = u.id AND a.action = 'WARNING') AS warnings
      """
          .formatted(ACTIVE_BOOKINGS_SQL);

  private static final String ROW_FROM =
      """
      FROM users u
      LEFT JOIN worker_profiles p ON p.user_id = u.id
      LEFT JOIN worker_wallets w ON w.worker_profile_id = p.id
      WHERE u.role IN ('CUSTOMER','WORKER')
        AND (:role IS NULL OR u.role = :role)
        AND (:status IS NULL OR u.status = :status)
        AND (:verification IS NULL OR p.verification_status = :verification)
        AND (:availability IS NULL OR p.availability = :availability)
        AND (:debtOnly = FALSE OR w.debt_balance > 0)
        AND (:start IS NULL OR u.created_at >= :start)
        AND (:end IS NULL OR u.created_at < :end)
        AND (:q IS NULL OR u.full_name LIKE :q OR u.email LIKE :q OR u.phone_number LIKE :q
             OR CAST(u.id AS CHAR) = :exact)
      """;

  @Transactional(readOnly = true)
  public PageResponse<UserRow> search(
      String q,
      String role,
      String status,
      String verification,
      String availability,
      boolean debtOnly,
      LocalDate registeredFrom,
      LocalDate registeredTo,
      String sort,
      int page,
      int size) {
    if (page < 0 || page > 10_000 || size < 1 || size > 100) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR);
    }
    check(role, Set.of("CUSTOMER", "WORKER"), "role");
    check(status, Set.of("ACTIVE", "INACTIVE", "SUSPENDED"), "status");
    check(
        verification,
        Set.of("UNVERIFIED", "PENDING", "APPROVED", "REJECTED", "REVOKED"),
        "verification");
    check(availability, Set.of("AVAILABLE", "UNAVAILABLE"), "availability");
    String order =
        switch (sort == null || sort.isBlank() ? "NEWEST" : sort) {
          case "NEWEST" -> "u.created_at DESC, u.id DESC";
          case "OLDEST" -> "u.created_at ASC, u.id ASC";
          case "NAME" -> "u.full_name ASC, u.id ASC";
          case "RATING" -> "avg_rating IS NULL, avg_rating DESC, u.id DESC";
          case "DEBT" -> "debt DESC, u.id DESC";
          default ->
              throw new ApiException(
                  ErrorCode.VALIDATION_ERROR, Map.of("sort", "Sắp xếp không hợp lệ."));
        };
    var zone = com.homerepair.admin.support.ReportPeriod.VIETNAM;
    Instant start = registeredFrom == null ? null : registeredFrom.atStartOfDay(zone).toInstant();
    Instant end =
        registeredTo == null ? null : registeredTo.plusDays(1).atStartOfDay(zone).toInstant();
    String pattern = like(q);
    String exact = q == null ? null : q.strip();
    long total =
        bind(
                db.sql("SELECT COUNT(*) " + ROW_FROM),
                role,
                status,
                verification,
                availability,
                debtOnly,
                start,
                end,
                pattern,
                exact)
            .query(Long.class)
            .single();
    var items =
        bind(
                db.sql(
                    ROW_SELECT + ROW_FROM + " ORDER BY " + order + " LIMIT :limit OFFSET :offset"),
                role,
                status,
                verification,
                availability,
                debtOnly,
                start,
                end,
                pattern,
                exact)
            .param("limit", size)
            .param("offset", (long) page * size)
            .query(AdminUserService::row)
            .list();
    return new PageResponse<>(items, page, size, total, (int) ((total + size - 1) / size));
  }

  @Transactional(readOnly = true)
  public UserDetail detail(long userId) {
    UserRow account = account(userId);
    boolean google =
        db.sql("SELECT google_subject IS NOT NULL FROM users WHERE id = ?")
            .param(userId)
            .query(Boolean.class)
            .single();
    Long profile = account.workerProfileId();
    boolean worker = "WORKER".equals(account.role());
    String owner = worker ? "b.worker_profile_id = :profile" : "b.customer_id = :user";
    Activity activity =
        db.sql(
                """
                SELECT
                  (SELECT COUNT(*) FROM service_requests r WHERE r.customer_id = :user),
                  (SELECT COUNT(*) FROM service_requests r WHERE r.customer_id = :user AND r.status = 'OPEN'),
                  (SELECT COUNT(*) FROM bookings b WHERE %1$s),
                  (SELECT COUNT(*) FROM bookings b WHERE %1$s AND b.status = 'COMPLETED'),
                  (SELECT COUNT(*) FROM bookings b WHERE %1$s AND b.status = 'CANCELLED'),
                  (SELECT COUNT(*) FROM dispute_cases c WHERE c.customer_id = :user OR c.worker_user_id = :user),
                  (SELECT MAX(created_at) FROM refresh_tokens t WHERE t.user_id = :user) AS last_sign_in
                """
                    .formatted(owner))
            .param("user", userId)
            .param("profile", profile)
            .query((rs, n) ->
                new Activity(
                    rs.getLong(1),
                    rs.getLong(2),
                    rs.getLong(3),
                    rs.getLong(4),
                    rs.getLong(5),
                    rs.getLong(6),
                    DatabaseUtc.read(rs, "last_sign_in")))
            .single();
    WorkerInfo workerInfo = worker && profile != null ? workerInfo(profile, account) : null;
    String bookingSelect =
        """
        SELECT b.id, b.service_request_id, r.title, b.status, b.payment_status,
          %s AS counterpart, COALESCE(b.final_total, b.agreed_total) AS amount, b.confirmed_at
        FROM bookings b JOIN service_requests r ON r.id = b.service_request_id
        JOIN users c ON c.id = b.customer_id
        JOIN worker_profiles wp ON wp.id = b.worker_profile_id JOIN users wu ON wu.id = wp.user_id
        WHERE %s
        """
            .formatted(worker ? "c.full_name" : "wu.full_name", owner);
    var active =
        db.sql(
                bookingSelect
                    + " AND b.status IN "
                    + ACTIVE_BOOKINGS_SQL
                    + " ORDER BY b.id DESC LIMIT 50")
            .param("user", userId)
            .param("profile", profile)
            .query(AdminUserService::booking)
            .list();
    var recent =
        db.sql(bookingSelect + " ORDER BY b.id DESC LIMIT 10")
            .param("user", userId)
            .param("profile", profile)
            .query(AdminUserService::booking)
            .list();
    var requests =
        worker
            ? List.<RequestBrief>of()
            : db.sql(
                    """
                    SELECT r.id, r.title, sc.name, r.status, r.province_name, r.created_at
                    FROM service_requests r JOIN service_categories sc ON sc.id = r.service_category_id
                    WHERE r.customer_id = ? ORDER BY r.id DESC LIMIT 10
                    """)
                .param(userId)
                .query((rs, n) ->
                    new RequestBrief(
                        rs.getLong(1),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getString(4),
                        rs.getString(5),
                        DatabaseUtc.read(rs, "created_at")))
                .list();
    var cases =
        db.sql(
                """
                SELECT id, booking_id, category, status, opened_by_role, created_at FROM dispute_cases
                WHERE customer_id = ? OR worker_user_id = ? ORDER BY id DESC LIMIT 20
                """)
            .params(userId, userId)
            .query((rs, n) ->
                new CaseBrief(
                    rs.getLong(1),
                    rs.getLong(2),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getString(5),
                    DatabaseUtc.read(rs, "created_at")))
            .list();
    return new UserDetail(
        account, google, activity, workerInfo, actions(userId), active, recent, requests, cases);
  }

  private WorkerInfo workerInfo(long profileId, UserRow account) {
    var profile =
        db.sql(
                """
                SELECT current_application_id, approved_application_id, approved_at,
                  (SELECT COUNT(*) FROM bookings b WHERE b.worker_profile_id = p.id AND b.status = 'COMPLETED') AS completed,
                  (SELECT COUNT(*) FROM bookings b WHERE b.worker_profile_id = p.id AND b.status = 'CANCELLED'
                     AND b.closure_reason IN ('WORKER_CANCELLED','WORKER_NO_SHOW')) AS worker_cancelled
                FROM worker_profiles p WHERE p.id = ?
                """)
            .param(profileId)
            .query((rs, n) ->
                new Object[] {
                  rs.getObject(1, Long.class),
                  rs.getObject(2, Long.class),
                  DatabaseUtc.read(rs, "approved_at"),
                  rs.getLong("completed"),
                  rs.getLong("worker_cancelled")
                })
            .single();
    long completed = (long) profile[3];
    long denominator = completed + (long) profile[4];
    Double rate = denominator == 0 ? null : Math.round(completed * 1000.0 / denominator) / 10.0;
    var wallet =
        db.sql(
                """
                SELECT w.*, (SELECT COALESCE(SUM(d.outstanding_amount),0) FROM worker_debts d
                  WHERE d.wallet_id = w.id AND d.status = 'OPEN' AND d.due_at < ?) AS overdue
                FROM worker_wallets w WHERE w.worker_profile_id = ?
                """)
            .params(DatabaseUtc.write(clock.instant()), profileId)
            .query((rs, n) ->
                new WalletBrief(
                    rs.getLong("id"),
                    rs.getString("status"),
                    rs.getLong("available_balance"),
                    rs.getLong("pending_balance"),
                    rs.getLong("deposit_balance"),
                    rs.getLong("locked_balance"),
                    rs.getLong("debt_balance"),
                    rs.getLong("reserved_commission"),
                    rs.getLong("overdue")))
            .optional()
            .orElse(null);
    return new WorkerInfo(
        profileId,
        account.verificationStatus(),
        account.availability(),
        (Long) profile[0],
        (Long) profile[1],
        (Instant) profile[2],
        account.averageRating(),
        account.reviewCount(),
        completed,
        rate,
        wallet);
  }

  private UserRow account(long userId) {
    return db.sql(
            ROW_SELECT
                + " FROM users u LEFT JOIN worker_profiles p ON p.user_id = u.id"
                + " LEFT JOIN worker_wallets w ON w.worker_profile_id = p.id"
                + " WHERE u.id = :id AND u.role IN ('CUSTOMER','WORKER')")
        .param("id", userId)
        .query(AdminUserService::row)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  public List<AccountAction> actions(long userId) {
    return db.sql(
            """
            SELECT a.*, u.full_name FROM user_account_actions a JOIN users u ON u.id = a.admin_id
            WHERE a.user_id = ? ORDER BY a.id DESC LIMIT 100
            """)
        .param(userId)
        .query((rs, n) ->
            new AccountAction(
                rs.getLong("id"),
                rs.getString("action"),
                rs.getString("reason"),
                rs.getString("full_name"),
                rs.getObject("dispute_case_id", Long.class),
                DatabaseUtc.read(rs, "created_at")))
        .list();
  }

  // --- decisions ---------------------------------------------------------------------------------

  /**
   * Suspends an active customer or worker account. The account's session version changes, so
   * existing access tokens stop working at the next request and refresh tokens are revoked; sign-in
   * is refused while suspended. Existing bookings, invoices, debts and wallets are kept: they are
   * listed for the administrator, who resolves them through the booking, dispute and finance
   * workflows.
   */
  public UserDetail suspend(long adminId, long userId, Decision decision) {
    String reason = requireReason(decision);
    var current = lockTarget(userId);
    if (!current[1].equals("ACTIVE")) throw new ApiException(ErrorCode.ACCOUNT_STATUS_CONFLICT);
    Instant now = now();
    db.sql(
            "UPDATE users SET status = 'SUSPENDED', session_version = session_version + 1, updated_at = ? WHERE id = ?")
        .params(DatabaseUtc.write(now), userId)
        .update();
    db.sql("UPDATE refresh_tokens SET revoked_at = ? WHERE user_id = ? AND revoked_at IS NULL")
        .params(DatabaseUtc.write(now), userId)
        .update();
    long action = insertAction(userId, "SUSPENDED", reason, adminId, decision.disputeCaseId(), now);
    long activeBookings = countActiveBookings(userId);
    audit.record(
        AdminAudit.Entry.of(
                adminId, "ACCOUNT_SUSPENDED", AdminAudit.Category.ACCOUNT, "USER", userId)
            .reason(reason)
            .change("status=ACTIVE", "status=SUSPENDED, activeBookings=" + activeBookings)
            .outcome("SUSPENDED"));
    notifications.notify(
        userId,
        adminId,
        new Notice(
            "account-action:" + action,
            "Tài khoản của bạn đã bị tạm khóa. Lý do: " + shorten(reason),
            "/"),
        now);
    return detail(userId);
  }

  /** Restores a suspended account; the user can sign in again. */
  public UserDetail restore(long adminId, long userId, Decision decision) {
    String reason = requireReason(decision);
    var current = lockTarget(userId);
    if (!current[1].equals("SUSPENDED")) {
      throw new ApiException(ErrorCode.ACCOUNT_STATUS_CONFLICT);
    }
    Instant now = now();
    db.sql("UPDATE users SET status = 'ACTIVE', updated_at = ? WHERE id = ?")
        .params(DatabaseUtc.write(now), userId)
        .update();
    long action = insertAction(userId, "RESTORED", reason, adminId, decision.disputeCaseId(), now);
    audit.record(
        AdminAudit.Entry.of(
                adminId, "ACCOUNT_RESTORED", AdminAudit.Category.ACCOUNT, "USER", userId)
            .reason(reason)
            .change("status=SUSPENDED", "status=ACTIVE")
            .outcome("RESTORED"));
    notifications.notify(
        userId,
        adminId,
        new Notice("account-action:" + action, "Tài khoản của bạn đã được khôi phục", "/"),
        now);
    return detail(userId);
  }

  /** Records a formal warning (a violation) without restricting the account. */
  public UserDetail warn(long adminId, long userId, Decision decision) {
    String reason = requireReason(decision);
    var current = lockTarget(userId);
    Instant now = now();
    long action = insertAction(userId, "WARNING", reason, adminId, decision.disputeCaseId(), now);
    audit.record(
        AdminAudit.Entry.of(adminId, "ACCOUNT_WARNED", AdminAudit.Category.ACCOUNT, "USER", userId)
            .reason(reason)
            .change(
                null,
                "status="
                    + current[1]
                    + (decision.disputeCaseId() == null
                        ? ""
                        : ", case=" + decision.disputeCaseId()))
            .outcome("WARNING"));
    String home = current[0].equals("WORKER") ? "/worker/notifications" : "/customer/notifications";
    notifications.notify(
        userId,
        adminId,
        new Notice(
            "account-action:" + action,
            "Bạn nhận được cảnh báo từ quản trị viên: " + shorten(reason),
            home),
        now);
    return detail(userId);
  }

  /** Locks the target user row; returns {role, status}. Admin accounts cannot be managed here. */
  private String[] lockTarget(long userId) {
    var row =
        db.sql("SELECT role, status FROM users WHERE id = ? FOR UPDATE")
            .param(userId)
            .query((rs, n) -> new String[] {rs.getString(1), rs.getString(2)})
            .optional()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    if (row[0].equals("ADMIN")) throw new ApiException(ErrorCode.FORBIDDEN);
    return row;
  }

  private long insertAction(
      long userId, String action, String reason, long adminId, Long caseId, Instant now) {
    var key = new org.springframework.jdbc.support.GeneratedKeyHolder();
    db.sql(
            """
            INSERT INTO user_account_actions (user_id, action, reason, admin_id, dispute_case_id, created_at)
            VALUES (?,?,?,?,?,?)
            """)
        .params(userId, action, reason, adminId, caseId, DatabaseUtc.write(now))
        .update(key);
    return key.getKey().longValue();
  }

  private long countActiveBookings(long userId) {
    return db.sql(
            """
            SELECT COUNT(*) FROM bookings b LEFT JOIN worker_profiles p ON p.id = b.worker_profile_id
            WHERE (b.customer_id = ? OR p.user_id = ?) AND b.status IN
            """
                + ACTIVE_BOOKINGS_SQL)
        .params(userId, userId)
        .query(Long.class)
        .single();
  }

  // --- helpers -----------------------------------------------------------------------------------

  private static String requireReason(Decision decision) {
    String reason = decision == null || decision.reason() == null ? "" : decision.reason().strip();
    if (reason.length() < 10 || reason.length() > 1000) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("reason", "Nhập lý do (10–1000 ký tự)."));
    }
    return reason;
  }

  private static String shorten(String value) {
    return value.length() <= 120 ? value : value.substring(0, 117) + "…";
  }

  private static void check(String value, Set<String> allowed, String field) {
    if (value != null && !allowed.contains(value)) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of(field, "Giá trị không hợp lệ."));
    }
  }

  private static JdbcClient.StatementSpec bind(
      JdbcClient.StatementSpec spec,
      String role,
      String status,
      String verification,
      String availability,
      boolean debtOnly,
      Instant start,
      Instant end,
      String pattern,
      String exact) {
    return spec.param("role", role)
        .param("status", status)
        .param("verification", verification)
        .param("availability", availability)
        .param("debtOnly", debtOnly)
        .param("start", start == null ? null : DatabaseUtc.write(start))
        .param("end", end == null ? null : DatabaseUtc.write(end))
        .param("q", pattern)
        .param("exact", exact);
  }

  static String like(String q) {
    if (q == null || q.isBlank()) return null;
    String trimmed = q.strip();
    if (trimmed.length() > 100) trimmed = trimmed.substring(0, 100);
    return "%" + trimmed.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }

  private static UserRow row(ResultSet rs, int n) throws SQLException {
    var rating = rs.getBigDecimal("avg_rating");
    return new UserRow(
        rs.getLong("id"),
        rs.getString("full_name"),
        rs.getString("email"),
        rs.getString("phone_number"),
        rs.getString("role"),
        rs.getString("status"),
        DatabaseUtc.read(rs, "created_at"),
        rs.getObject("profile_id", Long.class),
        rs.getString("verification_status"),
        rs.getString("availability"),
        rating == null ? null : rating.doubleValue(),
        rs.getLong("review_count"),
        rs.getLong("debt"),
        rs.getLong("active_bookings"),
        rs.getLong("open_cases"),
        rs.getLong("warnings"));
  }

  private static BookingBrief booking(ResultSet rs, int n) throws SQLException {
    return new BookingBrief(
        rs.getLong("id"),
        rs.getLong("service_request_id"),
        rs.getString("title"),
        rs.getString("status"),
        rs.getString("payment_status"),
        rs.getString("counterpart"),
        rs.getObject("amount", Long.class),
        DatabaseUtc.read(rs, "confirmed_at"));
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
