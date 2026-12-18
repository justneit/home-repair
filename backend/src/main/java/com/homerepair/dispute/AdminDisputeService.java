package com.homerepair.dispute;

import com.homerepair.admin.bookings.AdminBookingService;
import com.homerepair.admin.support.ReportPeriod;
import com.homerepair.admin.users.AdminUserService;
import com.homerepair.audit.AdminAudit;
import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.service.BookingPayments;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.common.response.PageResponse;
import com.homerepair.finance.admin.AdminFinanceService;
import com.homerepair.finance.payment.DisputeService;
import com.homerepair.finance.payment.PaymentViews.DisputeView;
import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import com.homerepair.settings.SystemSettings;
import com.homerepair.user.entity.User;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrative case management: investigation, evidence requests and resolutions. Every write
 * locks the case row and checks the revision the administrator saw, so two administrators cannot
 * apply conflicting decisions; the second one receives 409 DISPUTE_STATUS_CONFLICT and reloads.
 *
 * <p>A resolution only uses existing business workflows: the booking workflow (resume, settle,
 * terminate, cancel), the payment dispute resolution (payable, adjusted, waived, released,
 * refunded) with the cash confirmation, and account sanctions. No status, price or balance is set
 * directly.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class AdminDisputeService {

  public record CaseRow(
      long id,
      long bookingId,
      String title,
      String category,
      String status,
      String openedByRole,
      String customerName,
      String workerName,
      boolean serviceSuspended,
      boolean paymentHeld,
      Instant evidenceDueAt,
      boolean evidenceOverdue,
      String assignedAdmin,
      String outcome,
      Instant createdAt,
      Instant updatedAt) {}

  public record CaseList(PageResponse<CaseRow> page, Map<String, Long> counts) {}

  public record Party(
      long userId,
      String name,
      String role,
      String accountStatus,
      long warnings,
      long casesAsParty,
      long activeBookings) {}

  public record EntryView(
      long id,
      String authorRole,
      String authorName,
      String kind,
      String visibility,
      String body,
      String fromStatus,
      String toStatus,
      Instant createdAt) {}

  public record AttachmentView(
      long id, long entryId, String uploaderRole, String contentType, long sizeBytes) {}

  public record Options(
      String bookingStatus,
      boolean bookingDecisionRequired,
      List<String> bookingActions,
      boolean paymentDecisionRequired,
      String paymentStage,
      List<String> paymentOutcomes,
      boolean cashPending) {}

  public record CaseDetail(
      CaseRow row,
      String description,
      String desiredOutcome,
      String bookingStatusAtOpen,
      String evidenceRequestedFrom,
      String resolutionSummary,
      String resolutionActions,
      String resolvedBy,
      Instant resolvedAt,
      Instant closedAt,
      int revision,
      Party customer,
      Party worker,
      List<EntryView> entries,
      List<AttachmentView> attachments,
      DisputeView paymentDispute,
      AdminBookingService.BookingDetail booking,
      boolean chatAvailable,
      Options options) {}

  public record Review(Integer revision, String note) {}

  public record EvidenceRequest(Integer revision, String from, String message) {}

  public record Note(String body) {}

  public record BookingDecision(
      String action, Long laborCost, Long materialCost, Boolean inspectionOnly) {}

  public record PaymentDecision(
      String outcome,
      Long laborCost,
      Long materialCost,
      Boolean inspectionOnly,
      Long refundCommissionable,
      Long refundMaterial,
      Boolean confirmCash) {}

  public record Sanction(String target, String kind) {}

  public record Resolution(
      Integer revision,
      String outcome,
      String summary,
      BookingDecision booking,
      PaymentDecision payment,
      Sanction sanction) {}

  public record Closure(Integer revision, String note) {}

  /** Result of a resolution: the online refund to execute after commit, if any. */
  public record Resolved(long caseId, Long refundToExecute) {}

  private static final Set<String> OUTCOMES = Set.of("UPHELD", "PARTIALLY_UPHELD", "DISMISSED");

  private final DisputeStore store;
  private final JdbcClient db;
  private final BookingPayments bookings;
  private final DisputeService payments;
  private final AdminFinanceService finance;
  private final AdminBookingService bookingReads;
  private final AdminUserService accounts;
  private final AdminAudit audit;
  private final NotificationService notifications;
  private final SystemSettings settings;
  private final Clock clock;

  public AdminDisputeService(
      DisputeStore store,
      JdbcClient db,
      BookingPayments bookings,
      DisputeService payments,
      AdminFinanceService finance,
      AdminBookingService bookingReads,
      AdminUserService accounts,
      AdminAudit audit,
      NotificationService notifications,
      SystemSettings settings,
      Clock clock) {
    this.store = store;
    this.db = db;
    this.bookings = bookings;
    this.payments = payments;
    this.finance = finance;
    this.bookingReads = bookingReads;
    this.accounts = accounts;
    this.audit = audit;
    this.notifications = notifications;
    this.settings = settings;
    this.clock = clock;
  }

  // --- list
  // ----------------------------------------------------------------------------------------

  private static final String ROW_SELECT =
      """
      SELECT c.*, r.title, cu.full_name AS customer_name, wu.full_name AS worker_name,
        au.full_name AS assigned_name,
        (c.payment_dispute_id IS NOT NULL AND EXISTS (SELECT 1 FROM payment_disputes pd
           WHERE pd.id = c.payment_dispute_id AND pd.status = 'OPEN')) AS payment_held
      """;

  private static final String ROW_FROM =
      """
      FROM dispute_cases c JOIN service_requests r ON r.id = c.service_request_id
      JOIN users cu ON cu.id = c.customer_id JOIN users wu ON wu.id = c.worker_user_id
      LEFT JOIN users au ON au.id = c.assigned_admin_id
      """;

  private static final String ROW_WHERE =
      """
      WHERE (:status IS NULL OR (:status = 'ACTIVE' AND c.status IN ('OPEN','UNDER_REVIEW','AWAITING_EVIDENCE'))
             OR c.status = :status)
        AND (:category IS NULL OR c.category = :category)
        AND (:role IS NULL OR c.opened_by_role = :role)
        AND (:booking IS NULL OR c.booking_id = :booking)
        AND (:mine IS NULL OR c.assigned_admin_id = :mine)
        AND (:start IS NULL OR c.created_at >= :start) AND (:end IS NULL OR c.created_at < :end)
        AND (:q IS NULL OR r.title LIKE :q OR cu.full_name LIKE :q OR wu.full_name LIKE :q
             OR c.description LIKE :q OR CAST(c.id AS CHAR) = :exact)
      """;

  @Transactional(readOnly = true)
  public CaseList list(
      long adminId,
      String q,
      String status,
      String category,
      String role,
      Long bookingId,
      boolean mine,
      LocalDate from,
      LocalDate to,
      int page,
      int size) {
    if (page < 0 || page > 10_000 || size < 1 || size > 100) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR);
    }
    if (category != null) DisputeCaseService.category(category);
    if (status != null
        && !Set.of(
                "ACTIVE",
                "OPEN",
                "UNDER_REVIEW",
                "AWAITING_EVIDENCE",
                "RESOLVED",
                "CLOSED",
                "WITHDRAWN")
            .contains(status)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("status", "Trạng thái không hợp lệ."));
    }
    var zone = ReportPeriod.VIETNAM;
    var start = from == null ? null : DatabaseUtc.write(from.atStartOfDay(zone).toInstant());
    var end = to == null ? null : DatabaseUtc.write(to.plusDays(1).atStartOfDay(zone).toInstant());
    String pattern = like(q);
    Instant now = clock.instant();
    long total =
        db.sql("SELECT COUNT(*) " + ROW_FROM + ROW_WHERE)
            .param("status", status)
            .param("category", category)
            .param("role", role)
            .param("booking", bookingId)
            .param("mine", mine ? adminId : null)
            .param("start", start)
            .param("end", end)
            .param("q", pattern)
            .param("exact", q == null ? null : q.strip())
            .query(Long.class)
            .single();
    var items =
        db.sql(
                ROW_SELECT
                    + ROW_FROM
                    + ROW_WHERE
                    + """
                     ORDER BY CASE c.status WHEN 'OPEN' THEN 0 WHEN 'AWAITING_EVIDENCE' THEN 1
                       WHEN 'UNDER_REVIEW' THEN 2 ELSE 3 END, c.created_at ASC, c.id ASC
                     LIMIT :limit OFFSET :offset
                    """)
            .param("status", status)
            .param("category", category)
            .param("role", role)
            .param("booking", bookingId)
            .param("mine", mine ? adminId : null)
            .param("start", start)
            .param("end", end)
            .param("q", pattern)
            .param("exact", q == null ? null : q.strip())
            .param("limit", size)
            .param("offset", (long) page * size)
            .query((rs, n) -> row(DisputeStore.row(rs, n), rs, now))
            .list();
    Map<String, Long> counts = new LinkedHashMap<>();
    db.sql("SELECT status, COUNT(*) FROM dispute_cases GROUP BY status")
        .query((rs, n) -> counts.put(rs.getString(1), rs.getLong(2)))
        .list();
    return new CaseList(
        new PageResponse<>(items, page, size, total, (int) ((total + size - 1) / size)), counts);
  }

  private CaseRow row(DisputeStore.CaseRow c, java.sql.ResultSet rs, Instant now)
      throws java.sql.SQLException {
    return new CaseRow(
        c.id(),
        c.bookingId(),
        rs.getString("title"),
        c.category(),
        c.status(),
        c.openedByRole(),
        rs.getString("customer_name"),
        rs.getString("worker_name"),
        c.serviceSuspended(),
        rs.getBoolean("payment_held"),
        c.evidenceDueAt(),
        c.evidenceDueAt() != null
            && c.status().equals("AWAITING_EVIDENCE")
            && c.evidenceDueAt().isBefore(now),
        rs.getString("assigned_name"),
        c.outcome(),
        c.createdAt(),
        c.updatedAt());
  }

  // --- detail
  // --------------------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public CaseDetail detail(long id) {
    var c = store.get(id);
    Instant now = clock.instant();
    CaseRow row =
        db.sql(ROW_SELECT + ROW_FROM + " WHERE c.id = ?")
            .param(id)
            .query((rs, n) -> row(DisputeStore.row(rs, n), rs, now))
            .single();
    var entries =
        store.entries(id, null).stream()
            .map(e ->
                new EntryView(
                    e.id(),
                    e.authorRole(),
                    e.authorName(),
                    e.kind(),
                    e.visibility(),
                    e.body(),
                    e.fromStatus(),
                    e.toStatus(),
                    e.createdAt()))
            .toList();
    var attachments =
        store.attachments(id, null).stream()
            .map(a ->
                new AttachmentView(
                    a.id(),
                    a.entryId(),
                    a.uploadedById() == c.customerId() ? "CUSTOMER" : "WORKER",
                    a.contentType(),
                    a.sizeBytes()))
            .toList();
    DisputeView paymentDispute =
        c.paymentDisputeId() == null ? null : payments.get(c.paymentDisputeId());
    var booking = bookingReads.booking(c.bookingId());
    boolean chat =
        c.active()
            && db.sql(
                        """
                        SELECT COUNT(*) FROM chat_conversations cc
                        JOIN bookings b ON b.service_request_id = cc.service_request_id AND b.customer_id = cc.customer_id
                        JOIN worker_profiles p ON p.id = b.worker_profile_id AND p.user_id = cc.worker_id
                        WHERE b.id = ? AND cc.purged_at IS NULL
                        """)
                    .param(c.bookingId())
                    .query(Long.class)
                    .single()
                > 0;
    String resolvedBy =
        c.resolvedById() == null
            ? null
            : db.sql("SELECT full_name FROM users WHERE id = ?")
                .param(c.resolvedById())
                .query(String.class)
                .single();
    return new CaseDetail(
        row,
        c.description(),
        c.desiredOutcome(),
        c.bookingStatusAtOpen(),
        c.evidenceRequestedFrom(),
        c.resolutionSummary(),
        c.resolutionActions(),
        resolvedBy,
        c.resolvedAt(),
        c.closedAt(),
        c.revision(),
        party(c.customerId(), "CUSTOMER"),
        party(c.workerUserId(), "WORKER"),
        entries,
        attachments,
        paymentDispute,
        booking,
        chat,
        options(c, booking.booking().status(), paymentDispute));
  }

  private Options options(DisputeStore.CaseRow c, String bookingStatus, DisputeView payment) {
    boolean paymentOpen = payment != null && payment.status().equals("OPEN");
    List<String> actions =
        switch (bookingStatus) {
          case "DISPUTED" -> List.of("RESUME", "SETTLE", "TERMINATE");
          case "CONFIRMED", "ON_THE_WAY" -> List.of("CANCEL");
          default -> List.of();
        };
    boolean bookingRequired = c.active() && bookingStatus.equals("DISPUTED") && suspendsBooking(c);
    List<String> outcomes =
        !paymentOpen
            ? List.of()
            : payment.stage().equals("BEFORE_PAYMENT")
                ? List.of("PAYABLE", "ADJUSTED", "WAIVED")
                : List.of("RELEASED", "REFUNDED");
    boolean cash =
        paymentOpen
            && db.sql(
                        "SELECT COUNT(*) FROM cash_payments WHERE invoice_id = ? AND status IN ('AWAITING','MISMATCH')")
                    .param(payment.invoiceId())
                    .query(Long.class)
                    .single()
                > 0;
    return new Options(
        bookingStatus,
        bookingRequired,
        c.active() ? actions : List.of(),
        c.active() && paymentOpen,
        paymentOpen ? payment.stage() : null,
        outcomes,
        cash);
  }

  /** Whether this case decides the suspended booking (no other active case suspended it). */
  private boolean suspendsBooking(DisputeStore.CaseRow c) {
    if (c.serviceSuspended()) return true;
    return store.activeForBooking(c.bookingId()).stream()
        .noneMatch(other -> other.id() != c.id() && other.serviceSuspended());
  }

  private Party party(long userId, String role) {
    return db.sql(
            """
            SELECT u.full_name, u.status,
              (SELECT COUNT(*) FROM user_account_actions a WHERE a.user_id = u.id AND a.action = 'WARNING'),
              (SELECT COUNT(*) FROM dispute_cases c WHERE c.customer_id = u.id OR c.worker_user_id = u.id),
              (SELECT COUNT(*) FROM bookings b LEFT JOIN worker_profiles p ON p.id = b.worker_profile_id
                 WHERE (b.customer_id = u.id OR p.user_id = u.id)
                 AND b.status IN ('CONFIRMED','ON_THE_WAY','ARRIVED','IN_PROGRESS','AWAITING_CONFIRMATION','AWAITING_PAYMENT','DISPUTED'))
            FROM users u WHERE u.id = ?
            """)
        .param(userId)
        .query((rs, n) ->
            new Party(
                userId,
                rs.getString(1),
                role,
                rs.getString(2),
                rs.getLong(3),
                rs.getLong(4),
                rs.getLong(5)))
        .single();
  }

  /** An evidence image, with an audit record of the access. */
  public DisputeStore.FileData file(long adminId, long caseId, long attachmentId) {
    var file = store.file(caseId, attachmentId, null);
    audit.record(
        AdminAudit.Entry.of(
                adminId,
                "DISPUTE_EVIDENCE_FILE",
                AdminAudit.Category.EVIDENCE,
                "DISPUTE_CASE",
                caseId)
            .change(null, "attachment=" + attachmentId));
    return file;
  }

  // --- investigation
  // -------------------------------------------------------------------------------

  /** Starts (or resumes) the investigation and assigns the case to the administrator. */
  public CaseDetail review(User admin, long id, Review review) {
    var c = lockActive(id, review == null ? null : review.revision());
    if (c.status().equals("UNDER_REVIEW")
        && Long.valueOf(admin.getId()).equals(c.assignedAdminId())) {
      throw new ApiException(ErrorCode.DISPUTE_STATUS_CONFLICT);
    }
    Instant now = now();
    db.sql(
            "UPDATE dispute_cases SET assigned_admin_id = ?, evidence_requested_from = NULL, evidence_due_at = NULL WHERE id = ?")
        .params(admin.getId(), id)
        .update();
    String note =
        review == null || review.note() == null || review.note().isBlank()
            ? "Quản trị viên đang xem xét hồ sơ."
            : DisputeCaseService.text(review.note(), 1, 1000, "note");
    if (c.status().equals("UNDER_REVIEW")) {
      store.touch(id, now);
      store.entry(
          id, admin.getId(), "ADMIN", "ADMIN_NOTE", "ADMIN", "Nhận xử lý hồ sơ.", null, null, now);
    } else {
      store.status(c, "UNDER_REVIEW", admin.getId(), "ADMIN", note, now);
    }
    audit.record(
        AdminAudit.Entry.of(
                admin.getId(),
                "DISPUTE_REVIEW_STARTED",
                AdminAudit.Category.DISPUTE,
                "DISPUTE_CASE",
                id)
            .change("status=" + c.status(), "status=UNDER_REVIEW"));
    notifyParties(
        c,
        admin.getId(),
        "review:" + now.toEpochMilli(),
        "Khiếu nại #" + id + " đang được xem xét",
        now);
    return detail(id);
  }

  /** Asks one or both participants for more information within the evidence period. */
  public CaseDetail requestEvidence(User admin, long id, EvidenceRequest request) {
    if (request == null) throw new ApiException(ErrorCode.VALIDATION_ERROR);
    String from = request.from();
    if (!Set.of("CUSTOMER", "WORKER", "BOTH").contains(from == null ? "" : from)) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("from", "Chọn bên cần bổ sung."));
    }
    String message = DisputeCaseService.text(request.message(), 10, 1000, "message");
    var c = lockActive(id, request.revision());
    Instant now = now();
    Instant due = now.plus(settings.duration(SystemSettings.Key.DISPUTE_EVIDENCE_DAYS));
    db.sql(
            """
            UPDATE dispute_cases SET evidence_requested_from = ?, evidence_due_at = ?,
              assigned_admin_id = COALESCE(assigned_admin_id, ?) WHERE id = ?
            """)
        .params(from, DatabaseUtc.write(due), admin.getId(), id)
        .update();
    String visibility = from.equals("BOTH") ? "ALL" : from;
    if (!c.status().equals("AWAITING_EVIDENCE")) {
      store.status(c, "AWAITING_EVIDENCE", admin.getId(), "ADMIN", null, now);
    } else {
      store.touch(id, now);
    }
    long entry =
        store.entry(
            id, admin.getId(), "ADMIN", "EVIDENCE_REQUEST", visibility, message, null, null, now);
    audit.record(
        AdminAudit.Entry.of(
                admin.getId(),
                "DISPUTE_EVIDENCE_REQUESTED",
                AdminAudit.Category.DISPUTE,
                "DISPUTE_CASE",
                id)
            .reason(message)
            .change("status=" + c.status(), "status=AWAITING_EVIDENCE, from=" + from));
    for (String role : from.equals("BOTH") ? List.of("CUSTOMER", "WORKER") : List.of(from)) {
      long user = role.equals("CUSTOMER") ? c.customerId() : c.workerUserId();
      notifications.notify(
          user,
          admin.getId(),
          new Notice(
              "dispute-case:" + id + ":request:" + entry,
              "Vui lòng bổ sung thông tin cho khiếu nại #" + id,
              DisputeCaseService.path(c, role)),
          now);
    }
    return detail(id);
  }

  /** Internal note (administrators only); does not change the case. */
  public CaseDetail note(User admin, long id, Note note) {
    String body = DisputeCaseService.text(note == null ? null : note.body(), 3, 2000, "body");
    var c = store.lock(id);
    Instant now = now();
    store.entry(c.id(), admin.getId(), "ADMIN", "ADMIN_NOTE", "ADMIN", body, null, null, now);
    db.sql("UPDATE dispute_cases SET updated_at = ? WHERE id = ?")
        .params(DatabaseUtc.write(now), id)
        .update();
    return detail(id);
  }

  // --- resolution
  // ----------------------------------------------------------------------------------

  /**
   * Resolves an active case in one transaction: the booking decision, the payment decision and an
   * optional sanction are applied through their workflows, then the case is resolved and both
   * participants are notified. Returns the online refund to execute after the commit.
   */
  public Resolved resolve(User admin, long id, Resolution resolution) {
    if (resolution == null) throw new ApiException(ErrorCode.VALIDATION_ERROR);
    String outcome = resolution.outcome();
    if (outcome == null || !OUTCOMES.contains(outcome)) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("outcome", "Chọn kết luận."));
    }
    String summary = DisputeCaseService.text(resolution.summary(), 10, 1000, "summary");
    var snapshot = store.get(id);
    // Lock order: request and booking (booking module), then the case.
    bookings.lock(snapshot.bookingId());
    var c = lockActive(id, resolution.revision());
    String bookingStatus =
        db.sql("SELECT status FROM bookings WHERE id = ?")
            .param(c.bookingId())
            .query(String.class)
            .single();
    DisputeView payment = c.paymentDisputeId() == null ? null : payments.get(c.paymentDisputeId());
    Options options = options(c, bookingStatus, payment);
    var errors = new LinkedHashMap<String, String>();
    BookingDecision bd = resolution.booking();
    String bookingAction =
        bd == null || bd.action() == null || bd.action().isBlank() ? null : bd.action();
    if (bookingAction == null && options.bookingDecisionRequired()) {
      errors.put("booking.action", "Dịch vụ đang tạm dừng: chọn cách xử lý lịch dịch vụ.");
    }
    if (bookingAction != null && !options.bookingActions().contains(bookingAction)) {
      errors.put("booking.action", "Thao tác không phù hợp với trạng thái lịch dịch vụ.");
    }
    PaymentDecision pd = resolution.payment();
    String paymentOutcome =
        pd == null || pd.outcome() == null || pd.outcome().isBlank() ? null : pd.outcome();
    if (options.paymentDecisionRequired() && paymentOutcome == null) {
      errors.put("payment.outcome", "Thanh toán đang bị giữ: chọn cách xử lý.");
    }
    if (paymentOutcome != null && !options.paymentOutcomes().contains(paymentOutcome)) {
      errors.put("payment.outcome", "Kết quả thanh toán không phù hợp.");
    }
    boolean confirmCash = pd != null && Boolean.TRUE.equals(pd.confirmCash());
    if (confirmCash && !("PAYABLE".equals(paymentOutcome) && options.cashPending())) {
      errors.put("payment.confirmCash", "Chỉ xác nhận tiền mặt khi giữ nguyên số tiền phải trả.");
    }
    if (outcome.equals("DISMISSED") && "REFUNDED".equals(paymentOutcome)) {
      errors.put("payment.outcome", "Không thể hoàn tiền khi bác bỏ khiếu nại.");
    }
    Sanction sanction = resolution.sanction();
    if (sanction != null
        && (sanction.target() == null
            || !Set.of("CUSTOMER", "WORKER").contains(sanction.target())
            || sanction.kind() == null
            || !Set.of("WARNING", "SUSPEND").contains(sanction.kind()))) {
      errors.put("sanction", "Chọn bên và hình thức xử lý.");
    }
    if (!errors.isEmpty()) throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.copyOf(errors));

    Instant now = now();
    List<String> actions = new ArrayList<>();
    Long[] refund = {null};
    String note = "Khiếu nại #" + id + ": " + summary;
    String bookingNote = note.length() > 500 ? note.substring(0, 500) : note;
    DisputeLinking.run(() -> {
      if (bookingAction != null) {
        switch (bookingAction) {
          case "RESUME" -> {
            bookings.resumeAfterDispute(c.bookingId(), bookingNote, Actor.admin(admin));
            actions.add("Tiếp tục / khắc phục dịch vụ");
          }
          case "SETTLE" -> {
            long labor = amount(bd.laborCost(), "booking.laborCost");
            boolean inspection = Boolean.TRUE.equals(bd.inspectionOnly());
            long material = inspection ? 0 : amount(bd.materialCost(), "booking.materialCost");
            finance.resolveBookingDispute(
                admin, c.bookingId(), labor, material, inspection, bookingNote);
            actions.add(
                "Chốt số tiền phải trả: công %d, vật tư %d%s"
                    .formatted(labor, material, inspection ? " (phí kiểm tra)" : ""));
          }
          case "TERMINATE" -> {
            bookings.terminateAfterDispute(c.bookingId(), bookingNote, Actor.admin(admin));
            actions.add("Chấp thuận dừng dịch vụ, không thu phí");
          }
          case "CANCEL" -> {
            bookings.cancelByAdmin(c.bookingId(), bookingNote, Actor.admin(admin));
            actions.add("Hủy lịch dịch vụ (trước khi thực hiện)");
          }
          default -> throw new IllegalStateException(bookingAction);
        }
      }
      if (paymentOutcome != null) {
        refund[0] =
            payments.resolve(
                admin.getId(),
                admin,
                c.paymentDisputeId(),
                new DisputeService.Resolution(
                    DisputeService.Outcome.valueOf(paymentOutcome),
                    pd.laborCost(),
                    pd.materialCost(),
                    pd.inspectionOnly(),
                    pd.refundCommissionable(),
                    pd.refundMaterial(),
                    bookingNote));
        actions.add("Thanh toán: " + paymentOutcome);
        if (confirmCash) {
          finance.resolveCash(admin, payment.invoiceId(), true, bookingNote);
          actions.add("Xác nhận đã nhận tiền mặt");
        }
      }
    });
    if (sanction != null) {
      long target = sanction.target().equals("CUSTOMER") ? c.customerId() : c.workerUserId();
      var decision = new AdminUserService.Decision(note, id);
      if (sanction.kind().equals("SUSPEND")) {
        accounts.suspend(admin.getId(), target, decision);
        actions.add(
            "Tạm khóa tài khoản " + (sanction.target().equals("CUSTOMER") ? "khách hàng" : "thợ"));
      } else {
        accounts.warn(admin.getId(), target, decision);
        actions.add("Cảnh báo " + (sanction.target().equals("CUSTOMER") ? "khách hàng" : "thợ"));
      }
    }
    String actionText =
        actions.isEmpty() ? "Không có thao tác nghiệp vụ" : String.join("; ", actions);
    db.sql(
            """
            UPDATE dispute_cases SET outcome = ?, resolution_summary = ?, resolution_actions = ?,
              resolved_by_id = ?, resolved_at = ?, evidence_requested_from = NULL, evidence_due_at = NULL
            WHERE id = ?
            """)
        .params(outcome, summary, actionText, admin.getId(), DatabaseUtc.write(now), id)
        .update();
    store.status(c, "RESOLVED", admin.getId(), "ADMIN", null, now);
    store.entry(
        id,
        admin.getId(),
        "ADMIN",
        "RESOLUTION",
        "ALL",
        summary + "\n" + actionText,
        null,
        null,
        now);
    audit.record(
        AdminAudit.Entry.of(
                admin.getId(), "DISPUTE_RESOLVED", AdminAudit.Category.DISPUTE, "DISPUTE_CASE", id)
            .reason(summary)
            .change(
                "status=" + c.status() + ", booking=" + bookingStatus,
                "status=RESOLVED, outcome=" + outcome + "; " + actionText)
            .outcome(outcome));
    notifyParties(c, admin.getId(), "resolved", "Khiếu nại #" + id + " đã có kết quả xử lý", now);
    return new Resolved(id, refund[0]);
  }

  /** Closes a resolved case after any follow-up (e.g. a refund) is complete. */
  public CaseDetail close(User admin, long id, Closure closure) {
    var c = store.lock(id);
    if (!c.status().equals("RESOLVED")
        || closure == null
        || closure.revision() == null
        || closure.revision() != c.revision()) {
      throw new ApiException(ErrorCode.DISPUTE_STATUS_CONFLICT);
    }
    String note =
        closure.note() == null || closure.note().isBlank()
            ? null
            : DisputeCaseService.text(closure.note(), 1, 1000, "note");
    Instant now = now();
    store.status(c, "CLOSED", admin.getId(), "ADMIN", note, now);
    db.sql("UPDATE dispute_cases SET closed_at = ? WHERE id = ?")
        .params(DatabaseUtc.write(now), id)
        .update();
    audit.record(
        AdminAudit.Entry.of(
                admin.getId(), "DISPUTE_CLOSED", AdminAudit.Category.DISPUTE, "DISPUTE_CASE", id)
            .reason(note)
            .change("status=RESOLVED", "status=CLOSED"));
    notifyParties(c, admin.getId(), "closed", "Hồ sơ khiếu nại #" + id + " đã đóng", now);
    return detail(id);
  }

  // --- helpers
  // -------------------------------------------------------------------------------------

  private DisputeStore.CaseRow lockActive(long id, Integer revision) {
    var c = store.lock(id);
    if (!c.active() || revision == null || revision != c.revision()) {
      throw new ApiException(ErrorCode.DISPUTE_STATUS_CONFLICT);
    }
    return c;
  }

  private void notifyParties(
      DisputeStore.CaseRow c, long admin, String event, String title, Instant now) {
    notifications.notify(
        c.customerId(),
        admin,
        new Notice(
            "dispute-case:" + c.id() + ":" + event, title, DisputeCaseService.path(c, "CUSTOMER")),
        now);
    notifications.notify(
        c.workerUserId(),
        admin,
        new Notice(
            "dispute-case:" + c.id() + ":" + event, title, DisputeCaseService.path(c, "WORKER")),
        now);
  }

  private static long amount(Long value, String field) {
    if (value == null || value < 0 || value > 1_000_000_000L) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of(field, "Số tiền không hợp lệ."));
    }
    return value;
  }

  private static String like(String q) {
    if (q == null || q.isBlank()) return null;
    String trimmed = q.strip();
    if (trimmed.length() > 100) trimmed = trimmed.substring(0, 100);
    return "%" + trimmed.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
