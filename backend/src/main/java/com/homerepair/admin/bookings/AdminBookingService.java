package com.homerepair.admin.bookings;

import com.homerepair.admin.support.ReportPeriod;
import com.homerepair.audit.AdminAudit;
import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.service.BookingPayments;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.common.response.PageResponse;
import com.homerepair.finance.admin.AdminFinanceService;
import com.homerepair.storage.FileStorageService;
import com.homerepair.user.entity.User;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Operational view of service requests, quotations and bookings for administrators. Reads are
 * aggregated in SQL and paginated. The only intervention is a reasoned cancellation of a booking
 * that has not been carried out yet; dispute outcomes go through the dispute workflow and money
 * through the finance workflows. Status, price and balances are never set directly.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED, readOnly = true)
public class AdminBookingService {

  // --- read models
  // ---------------------------------------------------------------------------------

  public record RequestRow(
      long id,
      String title,
      String category,
      String customerName,
      long customerId,
      String provinceName,
      String wardName,
      String status,
      long quotations,
      Long bookingId,
      Instant createdAt,
      Instant firstQuotationAt) {}

  public record Attachment(
      long id, String mediaType, String contentType, String filename, long sizeBytes) {}

  public record HistoryEntry(
      String action,
      String fromStatus,
      String toStatus,
      String note,
      String actor,
      String role,
      Instant at) {}

  public record QuotationRow(
      long id,
      long workerProfileId,
      String workerName,
      String status,
      String closedReason,
      long laborCost,
      long materialCost,
      Long inspectionFee,
      long estimatedTotal,
      int commissionRateBps,
      String approach,
      LocalDate appointmentDate,
      LocalTime appointmentTime,
      int durationMinutes,
      String notes,
      Instant submittedAt) {}

  public record RequestDetail(
      RequestRow request,
      String description,
      String scheduleType,
      LocalDate preferredDate,
      LocalTime preferredTime,
      Long estimatedBudget,
      String streetAddress,
      String cancellationReason,
      List<Attachment> attachments,
      List<HistoryEntry> history,
      List<QuotationRow> quotations,
      List<BookingRow> bookings) {}

  public record BookingRow(
      long id,
      long requestId,
      String title,
      String category,
      String customerName,
      long customerId,
      String workerName,
      long workerUserId,
      String status,
      String paymentStatus,
      String closureReason,
      String provinceName,
      LocalDate appointmentDate,
      LocalTime appointmentTime,
      long agreedTotal,
      Long finalTotal,
      Instant confirmedAt,
      Instant closedAt,
      long openCases) {}

  public record Adjustment(
      long id,
      int number,
      String status,
      long previousTotal,
      long laborCost,
      long materialCost,
      long total,
      String reason,
      Instant proposedAt,
      Instant decidedAt,
      String decisionNote) {}

  public record Reschedule(
      long id,
      String status,
      String proposedByRole,
      LocalDate previousDate,
      LocalTime previousTime,
      LocalDate proposedDate,
      LocalTime proposedTime,
      String reason,
      Instant createdAt,
      Instant respondedAt) {}

  public record Photo(long id, String phase) {}

  public record Report(
      long id,
      String status,
      String workSummary,
      String notes,
      String warrantyInfo,
      long laborCost,
      long materialCost,
      long total,
      Instant submittedAt,
      Instant reviewedAt,
      String customerFeedback,
      List<Photo> photos) {}

  public record ReviewBrief(
      long id, int rating, String feedback, boolean hidden, String response, Instant createdAt) {}

  public record CaseBrief(
      long id,
      String category,
      String status,
      String openedByRole,
      String outcome,
      Instant createdAt) {}

  public record InspectionStats(long inspected, long increases, long stopped) {}

  public record BookingDetail(
      InspectionStats inspectionStats,
      BookingRow booking,
      String wardName,
      String streetAddress,
      int durationMinutes,
      long laborCost,
      long materialCost,
      Long inspectionFee,
      int priceVersion,
      int commissionRateBps,
      Long finalLaborCost,
      Long finalMaterialCost,
      Long inspectionFeeCharged,
      Long commissionAmount,
      Long workerProceeds,
      String closureNote,
      String closedByRole,
      QuotationRow quotation,
      List<HistoryEntry> timeline,
      List<Adjustment> adjustments,
      List<Reschedule> reschedules,
      List<Report> reports,
      AdminFinanceService.PaymentDetail payment,
      ReviewBrief review,
      List<CaseBrief> cases,
      boolean cancellable) {}

  public record FileContent(byte[] content, String contentType, String filename) {}

  private final JdbcClient db;
  private final BookingPayments bookings;
  private final AdminFinanceService finance;
  private final AdminAudit audit;
  private final FileStorageService storage;

  public AdminBookingService(
      JdbcClient db,
      BookingPayments bookings,
      AdminFinanceService finance,
      AdminAudit audit,
      FileStorageService storage) {
    this.db = db;
    this.bookings = bookings;
    this.finance = finance;
    this.audit = audit;
    this.storage = storage;
  }

  // --- service requests
  // ----------------------------------------------------------------------------

  private static final String REQUEST_SELECT =
      """
      SELECT r.id, r.title, sc.name AS category, c.full_name AS customer_name, r.customer_id,
        r.province_name, r.ward_name, r.status, r.created_at,
        (SELECT COUNT(*) FROM quotations q WHERE q.service_request_id = r.id) AS quotations,
        (SELECT MAX(b.id) FROM bookings b WHERE b.service_request_id = r.id) AS booking_id,
        (SELECT MIN(q.submitted_at) FROM quotations q WHERE q.service_request_id = r.id) AS first_quote
      """;

  private static final String REQUEST_FROM =
      """
      FROM service_requests r JOIN service_categories sc ON sc.id = r.service_category_id
      JOIN users c ON c.id = r.customer_id
      WHERE (:status IS NULL OR r.status = :status)
        AND (:category IS NULL OR r.service_category_id = :category)
        AND (:province IS NULL OR r.province_code = :province)
        AND (:start IS NULL OR r.created_at >= :start) AND (:end IS NULL OR r.created_at < :end)
        AND (:q IS NULL OR r.title LIKE :q OR c.full_name LIKE :q OR CAST(r.id AS CHAR) = :exact)
      """;

  public PageResponse<RequestRow> requests(
      String q,
      String status,
      Long category,
      String province,
      LocalDate from,
      LocalDate to,
      int page,
      int size) {
    validatePage(page, size);
    check(
        status,
        Set.of(
            "OPEN",
            "ASSIGNED",
            "IN_PROGRESS",
            "AWAITING_PAYMENT",
            "COMPLETED",
            "WORKER_CANCELLED",
            "EXPIRED",
            "CANCELLED",
            "TERMINATED",
            "DISPUTED"));
    var range = range(from, to);
    String pattern = like(q);
    long total =
        bindFilters(
                db.sql("SELECT COUNT(*) " + REQUEST_FROM),
                q,
                status,
                category,
                province,
                range,
                pattern)
            .query(Long.class)
            .single();
    var items =
        bindFilters(
                db.sql(
                    REQUEST_SELECT
                        + REQUEST_FROM
                        + " ORDER BY r.id DESC LIMIT :limit OFFSET :offset"),
                q,
                status,
                category,
                province,
                range,
                pattern)
            .param("limit", size)
            .param("offset", (long) page * size)
            .query(AdminBookingService::requestRow)
            .list();
    return new PageResponse<>(items, page, size, total, (int) ((total + size - 1) / size));
  }

  public RequestDetail request(long id) {
    var row =
        bindFilters(
                db.sql(REQUEST_SELECT + REQUEST_FROM + " AND r.id = :id"),
                null,
                null,
                null,
                null,
                null,
                null)
            .param("id", id)
            .query(AdminBookingService::requestRow)
            .optional()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    var extra =
        db.sql(
                """
                SELECT description, schedule_type, preferred_date, preferred_time, estimated_budget,
                  street_address, cancellation_reason FROM service_requests WHERE id = ?
                """)
            .param(id)
            .query((rs, n) ->
                new Object[] {
                  rs.getString(1),
                  rs.getString(2),
                  rs.getObject(3, LocalDate.class),
                  rs.getObject(4, LocalTime.class),
                  rs.getObject(5, Long.class),
                  rs.getString(6),
                  rs.getString(7)
                })
            .single();
    var attachments =
        db.sql(
                """
                SELECT id, media_type, content_type, original_filename, size_bytes
                FROM service_request_attachments WHERE service_request_id = ? ORDER BY id
                """)
            .param(id)
            .query((rs, n) ->
                new Attachment(
                    rs.getLong(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getLong(5)))
            .list();
    var history =
        db.sql(
                """
                SELECT e.action, e.from_status, e.to_status, e.note, u.full_name, u.role, e.created_at
                FROM service_request_events e LEFT JOIN users u ON u.id = e.actor_id
                WHERE e.service_request_id = ? ORDER BY e.id
                """)
            .param(id)
            .query(AdminBookingService::history)
            .list();
    var quotations =
        db.sql(QUOTATION_SELECT + " WHERE q.service_request_id = ? ORDER BY q.id")
            .param(id)
            .query(AdminBookingService::quotation)
            .list();
    var related =
        db.sql(
                BOOKING_SELECT
                    + BOOKING_JOINS
                    + " WHERE b.service_request_id = ? ORDER BY b.id DESC")
            .param(id)
            .query(AdminBookingService::bookingRow)
            .list();
    return new RequestDetail(
        row,
        (String) extra[0],
        (String) extra[1],
        (LocalDate) extra[2],
        (LocalTime) extra[3],
        (Long) extra[4],
        (String) extra[5],
        (String) extra[6],
        attachments,
        history,
        quotations,
        related);
  }

  // --- bookings
  // ------------------------------------------------------------------------------------

  private static final String BOOKING_SELECT =
      """
      SELECT b.id, b.service_request_id, r.title, sc.name AS category, c.full_name AS customer_name,
        b.customer_id, wu.full_name AS worker_name, wu.id AS worker_user_id, b.status, b.payment_status,
        b.closure_reason, b.province_name, b.appointment_date, b.appointment_time, b.agreed_total,
        b.final_total, b.confirmed_at, b.closed_at,
        (SELECT COUNT(*) FROM dispute_cases dc WHERE dc.booking_id = b.id
          AND dc.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')) AS open_cases
      """;

  private static final String BOOKING_JOINS =
      """
      FROM bookings b JOIN service_requests r ON r.id = b.service_request_id
      JOIN service_categories sc ON sc.id = r.service_category_id
      JOIN users c ON c.id = b.customer_id
      JOIN worker_profiles wp ON wp.id = b.worker_profile_id JOIN users wu ON wu.id = wp.user_id
      """;

  private static final String BOOKING_FILTERS =
      """
      WHERE (:status IS NULL OR b.status = :status
          OR (:status='OVERDUE_CONFIRMATION' AND b.status='AWAITING_CONFIRMATION'
            AND b.completion_submitted_at <= UTC_TIMESTAMP(6) - INTERVAL 48 HOUR))
        AND (:payment IS NULL OR b.payment_status = :payment)
        AND (:category IS NULL OR r.service_category_id = :category)
        AND (:province IS NULL OR b.province_code = :province)
        AND (:start IS NULL OR b.confirmed_at >= :start) AND (:end IS NULL OR b.confirmed_at < :end)
        AND (:disputedOnly = FALSE OR EXISTS (SELECT 1 FROM dispute_cases dc WHERE dc.booking_id = b.id
              AND dc.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE')) OR b.status = 'DISPUTED')
        AND (:q IS NULL OR r.title LIKE :q OR c.full_name LIKE :q OR wu.full_name LIKE :q
             OR CAST(b.id AS CHAR) = :exact)
      """;

  public PageResponse<BookingRow> bookings(
      String q,
      String status,
      String paymentStatus,
      Long category,
      String province,
      boolean disputedOnly,
      LocalDate from,
      LocalDate to,
      int page,
      int size) {
    validatePage(page, size);
    check(
        status,
        Set.of(
            "CONFIRMED",
            "ON_THE_WAY",
            "ARRIVED",
            "IN_PROGRESS",
            "AWAITING_CONFIRMATION",
            "OVERDUE_CONFIRMATION",
            "AWAITING_PAYMENT",
            "COMPLETED",
            "CANCELLED",
            "TERMINATED",
            "DISPUTED"));
    check(paymentStatus, Set.of("NOT_DUE", "PENDING", "NOT_REQUIRED", "PAID"));
    var range = range(from, to);
    String pattern = like(q);
    long total =
        bindFilters(
                db.sql("SELECT COUNT(*) " + BOOKING_JOINS + BOOKING_FILTERS),
                q,
                status,
                category,
                province,
                range,
                pattern)
            .param("payment", paymentStatus)
            .param("disputedOnly", disputedOnly)
            .query(Long.class)
            .single();
    var items =
        bindFilters(
                db.sql(
                    BOOKING_SELECT
                        + BOOKING_JOINS
                        + BOOKING_FILTERS
                        + " ORDER BY b.id DESC LIMIT :limit OFFSET :offset"),
                q,
                status,
                category,
                province,
                range,
                pattern)
            .param("payment", paymentStatus)
            .param("disputedOnly", disputedOnly)
            .param("limit", size)
            .param("offset", (long) page * size)
            .query(AdminBookingService::bookingRow)
            .list();
    return new PageResponse<>(items, page, size, total, (int) ((total + size - 1) / size));
  }

  public BookingDetail booking(long id) {
    var row =
        db.sql(BOOKING_SELECT + BOOKING_JOINS + " WHERE b.id = ?")
            .param(id)
            .query(AdminBookingService::bookingRow)
            .optional()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    var fields =
        db.sql(
                """
                SELECT ward_name, street_address, duration_minutes, labor_cost, material_cost,
                  inspection_fee, price_version, commission_rate_bps, final_labor_cost,
                  final_material_cost, inspection_fee_charged, commission_amount, worker_proceeds,
                  closure_note, closed_by_role, quotation_id
                FROM bookings WHERE id = ?
                """)
            .param(id)
            .query((rs, n) ->
                new Object[] {
                  rs.getString(1),
                  rs.getString(2),
                  rs.getInt(3),
                  rs.getLong(4),
                  rs.getLong(5),
                  rs.getObject(6, Long.class),
                  rs.getInt(7),
                  rs.getInt(8),
                  rs.getObject(9, Long.class),
                  rs.getObject(10, Long.class),
                  rs.getObject(11, Long.class),
                  rs.getObject(12, Long.class),
                  rs.getObject(13, Long.class),
                  rs.getString(14),
                  rs.getString(15),
                  rs.getLong(16)
                })
            .single();
    var quotation =
        db.sql(QUOTATION_SELECT + " WHERE q.id = ?")
            .param(fields[15])
            .query(AdminBookingService::quotation)
            .optional()
            .orElse(null);
    var timeline =
        db.sql(
                """
                SELECT e.action, e.from_status, e.to_status, e.note, u.full_name, e.actor_role AS role, e.created_at
                FROM booking_events e LEFT JOIN users u ON u.id = e.actor_id
                WHERE e.booking_id = ? ORDER BY e.id
                """)
            .param(id)
            .query(AdminBookingService::history)
            .list();
    var adjustments =
        db.sql("SELECT * FROM booking_adjustments WHERE booking_id = ? ORDER BY id")
            .param(id)
            .query((rs, n) ->
                new Adjustment(
                    rs.getLong("id"),
                    rs.getInt("proposal_number"),
                    rs.getString("status"),
                    rs.getLong("previous_total"),
                    rs.getLong("labor_cost"),
                    rs.getLong("material_cost"),
                    rs.getLong("total"),
                    rs.getString("reason"),
                    DatabaseUtc.read(rs, "proposed_at"),
                    DatabaseUtc.read(rs, "decided_at"),
                    rs.getString("decision_note")))
            .list();
    var reschedules =
        db.sql("SELECT * FROM booking_reschedules WHERE booking_id = ? ORDER BY id")
            .param(id)
            .query((rs, n) ->
                new Reschedule(
                    rs.getLong("id"),
                    rs.getString("status"),
                    rs.getString("proposed_by_role"),
                    rs.getObject("previous_date", LocalDate.class),
                    rs.getObject("previous_time", LocalTime.class),
                    rs.getObject("proposed_date", LocalDate.class),
                    rs.getObject("proposed_time", LocalTime.class),
                    rs.getString("reason"),
                    DatabaseUtc.read(rs, "created_at"),
                    DatabaseUtc.read(rs, "responded_at")))
            .list();
    var photos =
        db.sql(
                """
                SELECT p.id, p.phase, p.report_id FROM booking_completion_photos p
                JOIN booking_completion_reports r ON r.id = p.report_id WHERE r.booking_id = ? ORDER BY p.id
                """)
            .param(id)
            .query(
                (rs, n) -> new Object[] {new Photo(rs.getLong(1), rs.getString(2)), rs.getLong(3)})
            .list();
    var reports =
        db.sql("SELECT * FROM booking_completion_reports WHERE booking_id = ? ORDER BY id")
            .param(id)
            .query((rs, n) -> {
              long reportId = rs.getLong("id");
              return new Report(
                  reportId,
                  rs.getString("status"),
                  rs.getString("work_summary"),
                  rs.getString("notes"),
                  rs.getString("warranty_info"),
                  rs.getLong("labor_cost"),
                  rs.getLong("material_cost"),
                  rs.getLong("total"),
                  DatabaseUtc.read(rs, "submitted_at"),
                  DatabaseUtc.read(rs, "reviewed_at"),
                  rs.getString("customer_feedback"),
                  photos.stream()
                      .filter(p -> (long) p[1] == reportId)
                      .map(p -> (Photo) p[0])
                      .toList());
            })
            .list();
    Long invoiceId =
        db.sql("SELECT id FROM booking_invoices WHERE booking_id = ?")
            .param(id)
            .query(Long.class)
            .optional()
            .orElse(null);
    var payment = invoiceId == null ? null : finance.payment(invoiceId);
    var review =
        db.sql(
                "SELECT id, rating, feedback, hidden, response, created_at FROM booking_reviews WHERE booking_id = ?")
            .param(id)
            .query((rs, n) ->
                new ReviewBrief(
                    rs.getLong(1),
                    rs.getInt(2),
                    rs.getString(3),
                    rs.getBoolean(4),
                    rs.getString(5),
                    DatabaseUtc.read(rs, "created_at")))
            .optional()
            .orElse(null);
    var cases =
        db.sql(
                "SELECT id, category, status, opened_by_role, outcome, created_at FROM dispute_cases WHERE booking_id = ? ORDER BY id DESC")
            .param(id)
            .query((rs, n) ->
                new CaseBrief(
                    rs.getLong(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getString(5),
                    DatabaseUtc.read(rs, "created_at")))
            .list();
    var stats =
        db.sql(
                """
                SELECT COUNT(*), COALESCE(SUM(EXISTS(SELECT 1 FROM booking_adjustments a WHERE a.booking_id=b.id AND a.total>a.previous_total)),0),
                  COALESCE(SUM(b.status IN ('CANCELLED','TERMINATED')),0)
                FROM bookings b JOIN worker_profiles w ON w.id=b.worker_profile_id
                WHERE w.user_id=? AND b.arrived_at IS NOT NULL
                """)
            .param(row.workerUserId())
            .query((rs, n) -> new InspectionStats(rs.getLong(1), rs.getLong(2), rs.getLong(3)))
            .single();
    return new BookingDetail(
        stats,
        row,
        (String) fields[0],
        (String) fields[1],
        (int) fields[2],
        (long) fields[3],
        (long) fields[4],
        (Long) fields[5],
        (int) fields[6],
        (int) fields[7],
        (Long) fields[8],
        (Long) fields[9],
        (Long) fields[10],
        (Long) fields[11],
        (Long) fields[12],
        (String) fields[13],
        (String) fields[14],
        quotation,
        timeline,
        adjustments,
        reschedules,
        reports,
        payment,
        review,
        cases,
        row.status().equals("CONFIRMED") || row.status().equals("ON_THE_WAY"));
  }

  // --- intervention
  // --------------------------------------------------------------------------------

  /**
   * Cancels a booking that has not been carried out (CONFIRMED or ON_THE_WAY) with a reason. Goes
   * through the booking workflow: history, request status, commission reservation release and
   * notifications behave as for any cancellation. Concurrent changes are serialized by the request
   * and booking row locks; a booking that moved on fails with BOOKING_STATUS_CONFLICT.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public BookingDetail cancel(User admin, long bookingId, String reason) {
    String text = reason == null ? "" : reason.strip();
    if (text.length() < 10 || text.length() > 500) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("reason", "Nhập lý do hủy (10–500 ký tự)."));
    }
    String before =
        db.sql("SELECT status FROM bookings WHERE id = ?")
            .param(bookingId)
            .query(String.class)
            .optional()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    var booking = bookings.cancelByAdmin(bookingId, text, Actor.admin(admin));
    audit.record(
        AdminAudit.Entry.of(
                admin.getId(),
                "BOOKING_CANCELLED_BY_ADMIN",
                AdminAudit.Category.BOOKING,
                "BOOKING",
                bookingId)
            .reason(text)
            .change("status=" + before, "status=" + booking.getStatus())
            .outcome("CANCELLED"));
    return booking(bookingId);
  }

  // --- private files
  // -------------------------------------------------------------------------------

  public FileContent requestAttachment(long attachmentId) {
    return db.sql(
            "SELECT storage_key, content_type, original_filename FROM service_request_attachments WHERE id = ?")
        .param(attachmentId)
        .query((rs, n) ->
            new FileContent(storage.read(rs.getString(1)), rs.getString(2), rs.getString(3)))
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  public FileContent completionPhoto(long photoId) {
    return db.sql("SELECT storage_key, content_type FROM booking_completion_photos WHERE id = ?")
        .param(photoId)
        .query((rs, n) ->
            new FileContent(storage.read(rs.getString(1)), rs.getString(2), "photo-" + photoId))
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  // --- helpers
  // -------------------------------------------------------------------------------------

  private static final String QUOTATION_SELECT =
      """
      SELECT q.id, q.worker_profile_id, u.full_name, q.status, q.closed_reason, q.labor_cost,
        q.material_cost, q.inspection_fee, q.estimated_total, q.commission_rate_bps, q.approach,
        q.appointment_date, q.appointment_time, q.duration_minutes, q.notes, q.submitted_at
      FROM quotations q JOIN worker_profiles p ON p.id = q.worker_profile_id JOIN users u ON u.id = p.user_id
      """;

  private record Range(Instant start, Instant end) {}

  private static Range range(LocalDate from, LocalDate to) {
    if (from != null && to != null && from.isAfter(to)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("from", "Ngày bắt đầu phải trước ngày kết thúc."));
    }
    return new Range(
        from == null ? null : from.atStartOfDay(ReportPeriod.VIETNAM).toInstant(),
        to == null ? null : to.plusDays(1).atStartOfDay(ReportPeriod.VIETNAM).toInstant());
  }

  private static JdbcClient.StatementSpec bindFilters(
      JdbcClient.StatementSpec spec,
      String q,
      String status,
      Long category,
      String province,
      Range range,
      String pattern) {
    return spec.param("status", status)
        .param("category", category)
        .param("province", province)
        .param(
            "start",
            range == null || range.start() == null ? null : DatabaseUtc.write(range.start()))
        .param("end", range == null || range.end() == null ? null : DatabaseUtc.write(range.end()))
        .param("q", pattern)
        .param("exact", q == null ? null : q.strip());
  }

  private static void validatePage(int page, int size) {
    if (page < 0 || page > 10_000 || size < 1 || size > 100) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR);
    }
  }

  private static void check(String value, Set<String> allowed) {
    if (value != null && !allowed.contains(value)) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("status", "Giá trị không hợp lệ."));
    }
  }

  static String like(String q) {
    if (q == null || q.isBlank()) return null;
    String trimmed = q.strip();
    if (trimmed.length() > 100) trimmed = trimmed.substring(0, 100);
    return "%" + trimmed.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }

  private static RequestRow requestRow(ResultSet rs, int n) throws SQLException {
    return new RequestRow(
        rs.getLong("id"),
        rs.getString("title"),
        rs.getString("category"),
        rs.getString("customer_name"),
        rs.getLong("customer_id"),
        rs.getString("province_name"),
        rs.getString("ward_name"),
        rs.getString("status"),
        rs.getLong("quotations"),
        rs.getObject("booking_id", Long.class),
        DatabaseUtc.read(rs, "created_at"),
        DatabaseUtc.read(rs, "first_quote"));
  }

  private static BookingRow bookingRow(ResultSet rs, int n) throws SQLException {
    return new BookingRow(
        rs.getLong("id"),
        rs.getLong("service_request_id"),
        rs.getString("title"),
        rs.getString("category"),
        rs.getString("customer_name"),
        rs.getLong("customer_id"),
        rs.getString("worker_name"),
        rs.getLong("worker_user_id"),
        rs.getString("status"),
        rs.getString("payment_status"),
        rs.getString("closure_reason"),
        rs.getString("province_name"),
        rs.getObject("appointment_date", LocalDate.class),
        rs.getObject("appointment_time", LocalTime.class),
        rs.getLong("agreed_total"),
        rs.getObject("final_total", Long.class),
        DatabaseUtc.read(rs, "confirmed_at"),
        DatabaseUtc.read(rs, "closed_at"),
        rs.getLong("open_cases"));
  }

  private static QuotationRow quotation(ResultSet rs, int n) throws SQLException {
    return new QuotationRow(
        rs.getLong(1),
        rs.getLong(2),
        rs.getString(3),
        rs.getString(4),
        rs.getString(5),
        rs.getLong(6),
        rs.getLong(7),
        rs.getObject(8, Long.class),
        rs.getLong(9),
        rs.getInt(10),
        rs.getString(11),
        rs.getObject(12, LocalDate.class),
        rs.getObject(13, LocalTime.class),
        rs.getInt(14),
        rs.getString(15),
        DatabaseUtc.read(rs, "submitted_at"));
  }

  private static HistoryEntry history(ResultSet rs, int n) throws SQLException {
    return new HistoryEntry(
        rs.getString("action"),
        rs.getString("from_status"),
        rs.getString("to_status"),
        rs.getString("note"),
        rs.getString("full_name"),
        rs.getString("role"),
        DatabaseUtc.read(rs, "created_at"));
  }
}
