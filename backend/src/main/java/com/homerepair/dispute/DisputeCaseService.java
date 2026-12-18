package com.homerepair.dispute;

import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.service.BookingPayments;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.common.response.PageResponse;
import com.homerepair.finance.payment.DisputeService;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.notification.NotificationService;
import com.homerepair.notification.NotificationService.Notice;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.settings.SystemSettings;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Complaints by booking participants. A case is about one booking; either participant may open one
 * per issue category while no case for that category is active. Opening a case can suspend the
 * service (the existing booking dispute) and holds an issued invoice when the complaint concerns
 * money (the existing payment dispute). Neither side is presumed responsible: statements of one
 * side are only visible to that side and to administrators.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class DisputeCaseService {

  public record Submission(
      Long bookingId,
      String category,
      String description,
      String desiredOutcome,
      Boolean suspendService) {}

  public record Statement(String body, Integer revision) {}

  public record Withdrawal(String reason, Integer revision) {}

  public record Eligibility(
      long bookingId,
      String bookingStatus,
      List<String> categories,
      List<String> activeCategories,
      boolean canSuspendService,
      Instant filingDeadline,
      boolean open) {}

  public record Summary(
      long id,
      long bookingId,
      long requestId,
      String title,
      String category,
      String status,
      String openedByRole,
      boolean openedByMe,
      String outcome,
      Instant evidenceDueAt,
      boolean evidenceRequestedFromMe,
      Instant createdAt,
      Instant updatedAt) {}

  public record AttachmentView(long id, long entryId, String contentType, long sizeBytes) {}

  public record EntryView(
      long id,
      String authorRole,
      boolean mine,
      String kind,
      String body,
      String fromStatus,
      String toStatus,
      Instant createdAt,
      List<AttachmentView> attachments) {}

  public record ParticipantView(
      Summary summary,
      String myRole,
      String description,
      String desiredOutcome,
      boolean serviceSuspended,
      boolean paymentHeld,
      String resolutionSummary,
      int revision,
      boolean canAddStatement,
      boolean canWithdraw,
      List<EntryView> entries) {}

  private static final Set<String> SUSPENDABLE =
      Set.of("ARRIVED", "IN_PROGRESS", "AWAITING_CONFIRMATION");

  private final DisputeStore store;
  private final JdbcClient db;
  private final BookingPayments bookings;
  private final DisputeService payments;
  private final UserRepository users;
  private final NotificationService notifications;
  private final BusinessNotifications business;
  private final SystemSettings settings;
  private final Clock clock;

  public DisputeCaseService(
      DisputeStore store,
      JdbcClient db,
      BookingPayments bookings,
      DisputeService payments,
      UserRepository users,
      NotificationService notifications,
      BusinessNotifications business,
      SystemSettings settings,
      Clock clock) {
    this.store = store;
    this.db = db;
    this.bookings = bookings;
    this.payments = payments;
    this.users = users;
    this.notifications = notifications;
    this.business = business;
    this.settings = settings;
    this.clock = clock;
  }

  record BookingRef(
      long id,
      long requestId,
      long customerId,
      long workerUserId,
      String status,
      Instant closedAt,
      String title) {

    String roleOf(long user) {
      if (user == customerId) return "CUSTOMER";
      if (user == workerUserId) return "WORKER";
      return null;
    }
  }

  BookingRef booking(long bookingId) {
    return db.sql(
            """
            SELECT b.id, b.service_request_id, b.customer_id, wp.user_id, b.status, b.closed_at, r.title
            FROM bookings b JOIN worker_profiles wp ON wp.id = b.worker_profile_id
            JOIN service_requests r ON r.id = b.service_request_id WHERE b.id = ?
            """)
        .param(bookingId)
        .query((rs, n) ->
            new BookingRef(
                rs.getLong(1),
                rs.getLong(2),
                rs.getLong(3),
                rs.getLong(4),
                rs.getString(5),
                DatabaseUtc.read(rs, "closed_at"),
                rs.getString(7)))
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  // --- eligibility and opening
  // ---------------------------------------------------------------------

  @Transactional(readOnly = true)
  public Eligibility eligibility(AuthenticatedUser principal, long bookingId) {
    User user = participant(principal);
    BookingRef b = booking(bookingId);
    String role = b.roleOf(user.getId());
    if (role == null) throw new ApiException(ErrorCode.NOT_FOUND);
    Instant deadline = deadline(b);
    boolean open = deadline == null || clock.instant().isBefore(deadline);
    var active =
        store.activeForBooking(bookingId).stream().map(DisputeStore.CaseRow::category).toList();
    var categories =
        Arrays.stream(DisputeCategory.values())
            .filter(c -> c.openableBy(role) && c.appliesTo(b.status()))
            .map(Enum::name)
            .filter(c -> !active.contains(c))
            .toList();
    return new Eligibility(
        bookingId,
        b.status(),
        open ? categories : List.of(),
        active,
        open && SUSPENDABLE.contains(b.status()),
        deadline,
        open && !categories.isEmpty());
  }

  /** Opens a case (statement and optional evidence images). */
  public ParticipantView open(
      AuthenticatedUser principal, Submission submission, List<MultipartFile> files) {
    User user = participant(principal);
    if (submission == null || submission.bookingId() == null) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of("bookingId", "Chọn lịch dịch vụ."));
    }
    DisputeCategory category = category(submission.category());
    String description = text(submission.description(), 20, 2000, "description");
    String desired =
        submission.desiredOutcome() == null || submission.desiredOutcome().isBlank()
            ? null
            : text(submission.desiredOutcome(), 1, 500, "desiredOutcome");
    var validated = store.validate(files);
    // Lock order of the booking module: request, then booking.
    bookings.lock(submission.bookingId());
    BookingRef b = booking(submission.bookingId());
    String role = b.roleOf(user.getId());
    if (role == null) throw new ApiException(ErrorCode.NOT_FOUND);
    if (!category.openableBy(role) || !category.appliesTo(b.status())) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("category", "Loại khiếu nại không phù hợp với lịch dịch vụ này."));
    }
    Instant now = now();
    Instant deadline = deadline(b);
    if (deadline != null && !now.isBefore(deadline)) {
      throw new ApiException(ErrorCode.DISPUTE_STATUS_CONFLICT);
    }
    boolean suspend = Boolean.TRUE.equals(submission.suspendService());
    if (suspend && !SUSPENDABLE.contains(b.status())) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("suspendService", "Chỉ tạm dừng được khi thợ đang ở nơi làm việc."));
    }
    long id =
        store.insertCase(
            b.id(),
            b.requestId(),
            b.customerId(),
            b.workerUserId(),
            user.getId(),
            role,
            category.name(),
            description,
            desired,
            b.status(),
            suspend,
            now);
    long entry =
        store.entry(id, user.getId(), role, "SUBMITTED", "ALL", description, null, "OPEN", now);
    store.store(id, entry, user.getId(), validated, now);
    DisputeLinking.run(() -> {
      if (suspend) {
        bookings.openDispute(b.id(), description, actor(user, role));
      }
      holdPayment(id, b, user, role, category, description);
    });
    notifyOpened(store.get(id), b, user.getId(), suspend, now);
    return view(store.get(id), user.getId());
  }

  /**
   * Opens a payment dispute for an issued invoice when the complaint concerns money, or links the
   * payment dispute that is already open. Online payments that are still processing are not held.
   */
  private void holdPayment(
      long caseId, BookingRef b, User user, String role, DisputeCategory category, String reason) {
    if (!category.affectsPayment(role)) return;
    var invoice =
        db.sql(
                "SELECT status, paid_amount, refunded_amount FROM booking_invoices WHERE booking_id = ?")
            .param(b.id())
            .query((rs, n) -> new Object[] {rs.getString(1), rs.getLong(2), rs.getLong(3)})
            .optional();
    if (invoice.isEmpty()) return;
    String status = (String) invoice.get()[0];
    Long existing =
        db.sql("SELECT id FROM payment_disputes WHERE booking_id = ? AND status = 'OPEN'")
            .param(b.id())
            .query(Long.class)
            .optional()
            .orElse(null);
    Long linked = existing;
    if (existing == null) {
      boolean holdable =
          status.equals("UNPAID")
              || status.equals("PENDING_CASH")
              || (status.equals("PAID")
                  && role.equals("CUSTOMER")
                  && (long) invoice.get()[2] < (long) invoice.get()[1]);
      if (!holdable) return;
      String text = reason.length() > 500 ? reason.substring(0, 500) : reason;
      linked = payments.open(b.id(), user, role, text, false).id();
    } else {
      boolean taken =
          db.sql(
                      "SELECT COUNT(*) FROM dispute_cases WHERE payment_dispute_id = ? AND status IN "
                          + DisputeStore.ACTIVE_SQL)
                  .param(existing)
                  .query(Long.class)
                  .single()
              > 0;
      if (taken) return;
    }
    db.sql("UPDATE dispute_cases SET payment_dispute_id = ? WHERE id = ?")
        .params(linked, caseId)
        .update();
  }

  private void notifyOpened(
      DisputeStore.CaseRow c, BookingRef b, long actor, boolean suspended, Instant now) {
    business.admins(
        actor,
        "dispute-case:" + c.id(),
        "Có khiếu nại mới cần xử lý (#" + c.id() + ")",
        "/admin/disputes/" + c.id(),
        now);
    // A suspended service already notifies both sides through the booking history.
    if (!suspended) {
      long other = c.openedByRole().equals("CUSTOMER") ? b.workerUserId() : b.customerId();
      notifications.notify(
          other,
          actor,
          new Notice(
              "dispute-case:" + c.id() + ":opened",
              "Có khiếu nại liên quan đến lịch dịch vụ của bạn",
              path(c, other == b.customerId() ? "CUSTOMER" : "WORKER")),
          now);
    }
  }

  // --- participant reads
  // ---------------------------------------------------------------------------

  @Transactional(readOnly = true)
  public PageResponse<Summary> mine(
      AuthenticatedUser principal, String status, int page, int size) {
    User user = participant(principal);
    if (page < 0 || size < 1 || size > 50) throw new ApiException(ErrorCode.VALIDATION_ERROR);
    String filter =
        status == null || status.isBlank() ? null : status.equals("ACTIVE") ? "ACTIVE" : status;
    String where =
        """
        FROM dispute_cases c JOIN service_requests r ON r.id = c.service_request_id
        WHERE (c.customer_id = :user OR c.worker_user_id = :user)
          AND (:status IS NULL OR (:status = 'ACTIVE' AND c.status IN %s) OR c.status = :status)
        """
            .formatted(DisputeStore.ACTIVE_SQL);
    long total =
        db.sql("SELECT COUNT(*) " + where)
            .param("user", user.getId())
            .param("status", filter)
            .query(Long.class)
            .single();
    var items =
        db.sql(
                "SELECT c.*, r.title "
                    + where
                    + " ORDER BY c.updated_at DESC, c.id DESC LIMIT :l OFFSET :o")
            .param("user", user.getId())
            .param("status", filter)
            .param("l", size)
            .param("o", (long) page * size)
            .query((rs, n) -> summary(DisputeStore.row(rs, n), rs.getString("title"), user.getId()))
            .list();
    return new PageResponse<>(items, page, size, total, (int) ((total + size - 1) / size));
  }

  @Transactional(readOnly = true)
  public ParticipantView get(AuthenticatedUser principal, long id) {
    User user = participant(principal);
    var c = store.get(id);
    if (c.roleOf(user.getId()) == null) throw new ApiException(ErrorCode.NOT_FOUND);
    return view(c, user.getId());
  }

  @Transactional(readOnly = true)
  public DisputeStore.FileData file(AuthenticatedUser principal, long id, long attachment) {
    User user = participant(principal);
    var c = store.get(id);
    if (c.roleOf(user.getId()) == null) throw new ApiException(ErrorCode.NOT_FOUND);
    return store.file(id, attachment, user.getId());
  }

  // --- participant actions
  // -------------------------------------------------------------------------

  /** Adds a statement and evidence. Answers an evidence request addressed to the participant. */
  public ParticipantView addStatement(
      AuthenticatedUser principal, long id, Statement statement, List<MultipartFile> files) {
    User user = participant(principal);
    String body = text(statement == null ? null : statement.body(), 5, 2000, "body");
    var validated = store.validate(files);
    var c = store.lock(id);
    String role = c.roleOf(user.getId());
    if (role == null) throw new ApiException(ErrorCode.NOT_FOUND);
    if (!c.active()) throw new ApiException(ErrorCode.DISPUTE_STATUS_CONFLICT);
    Instant now = now();
    long entry = store.entry(id, user.getId(), role, "STATEMENT", role, body, null, null, now);
    store.store(id, entry, user.getId(), validated, now);
    if (c.status().equals("AWAITING_EVIDENCE") && answered(c, role)) {
      db.sql(
              "UPDATE dispute_cases SET evidence_requested_from = NULL, evidence_due_at = NULL WHERE id = ?")
          .param(id)
          .update();
      store.status(c, "UNDER_REVIEW", null, "SYSTEM", "Đã nhận đủ bằng chứng được yêu cầu.", now);
    } else {
      store.touch(id, now);
    }
    business.admins(
        user.getId(),
        "dispute-case:" + id + ":entry:" + entry,
        "Khiếu nại #" + id + " có thông tin hoặc bằng chứng mới",
        "/admin/disputes/" + id,
        now);
    return view(store.get(id), user.getId());
  }

  /**
   * The opener withdraws an active case. Not possible once the service was suspended or a payment
   * is held, because those must be decided by an administrator.
   */
  public ParticipantView withdraw(AuthenticatedUser principal, long id, Withdrawal withdrawal) {
    User user = participant(principal);
    String reason = text(withdrawal == null ? null : withdrawal.reason(), 5, 500, "reason");
    var c = store.lock(id);
    if (c.roleOf(user.getId()) == null) throw new ApiException(ErrorCode.NOT_FOUND);
    if (c.openedById() != user.getId()
        || !c.active()
        || withdrawal.revision() == null
        || withdrawal.revision() != c.revision()
        || !withdrawable(c)) {
      throw new ApiException(ErrorCode.DISPUTE_STATUS_CONFLICT);
    }
    Instant now = now();
    store.status(c, "WITHDRAWN", user.getId(), c.openedByRole(), reason, now);
    db.sql("UPDATE dispute_cases SET closed_at = ? WHERE id = ?")
        .params(DatabaseUtc.write(now), id)
        .update();
    business.admins(
        user.getId(),
        "dispute-case:" + id + ":withdrawn",
        "Khiếu nại #" + id + " đã được người gửi rút lại",
        "/admin/disputes/" + id,
        now);
    return view(store.get(id), user.getId());
  }

  // --- views
  // ---------------------------------------------------------------------------------------

  ParticipantView view(DisputeStore.CaseRow c, long userId) {
    String role = c.roleOf(userId);
    String title =
        db.sql("SELECT title FROM service_requests WHERE id = ?")
            .param(c.requestId())
            .query(String.class)
            .single();
    var attachments = store.attachments(c.id(), userId);
    var entries =
        store.entries(c.id(), role).stream()
            .map(e ->
                new EntryView(
                    e.id(),
                    e.authorRole(),
                    e.authorId() != null && e.authorId() == userId,
                    e.kind(),
                    e.body(),
                    e.fromStatus(),
                    e.toStatus(),
                    e.createdAt(),
                    attachments.stream()
                        .filter(a -> a.entryId() == e.id())
                        .map(a ->
                            new AttachmentView(a.id(), a.entryId(), a.contentType(), a.sizeBytes()))
                        .toList()))
            .toList();
    boolean held =
        c.paymentDisputeId() != null
            && db.sql("SELECT status FROM payment_disputes WHERE id = ?")
                .param(c.paymentDisputeId())
                .query(String.class)
                .single()
                .equals("OPEN");
    return new ParticipantView(
        summary(c, title, userId),
        role,
        c.description(),
        c.desiredOutcome(),
        c.serviceSuspended(),
        held,
        c.resolutionSummary(),
        c.revision(),
        c.active(),
        c.active() && c.openedById() == userId && withdrawable(c),
        entries);
  }

  private boolean withdrawable(DisputeStore.CaseRow c) {
    boolean bookingDisputed =
        c.serviceSuspended()
            && "DISPUTED"
                .equals(
                    db.sql("SELECT status FROM bookings WHERE id = ?")
                        .param(c.bookingId())
                        .query(String.class)
                        .single());
    boolean paymentOpen =
        c.paymentDisputeId() != null
            && db.sql("SELECT COUNT(*) FROM payment_disputes WHERE id = ? AND status = 'OPEN'")
                    .param(c.paymentDisputeId())
                    .query(Long.class)
                    .single()
                > 0;
    return !bookingDisputed && !paymentOpen;
  }

  private Summary summary(DisputeStore.CaseRow c, String title, long userId) {
    String role = c.roleOf(userId);
    boolean requested =
        c.status().equals("AWAITING_EVIDENCE")
            && c.evidenceRequestedFrom() != null
            && (c.evidenceRequestedFrom().equals("BOTH") || c.evidenceRequestedFrom().equals(role));
    return new Summary(
        c.id(),
        c.bookingId(),
        c.requestId(),
        title,
        c.category(),
        c.status(),
        c.openedByRole(),
        c.openedById() == userId,
        c.outcome(),
        c.evidenceDueAt(),
        requested,
        c.createdAt(),
        c.updatedAt());
  }

  /** Whether every side asked for evidence has answered since the latest request. */
  private boolean answered(DisputeStore.CaseRow c, String role) {
    String from = c.evidenceRequestedFrom();
    if (from == null) return false;
    if (!from.equals("BOTH")) return from.equals(role);
    String other = role.equals("CUSTOMER") ? "WORKER" : "CUSTOMER";
    return db.sql(
                """
                SELECT COUNT(*) FROM dispute_case_entries e WHERE e.case_id = ? AND e.kind = 'STATEMENT'
                  AND e.author_role = ? AND e.id > (SELECT MAX(id) FROM dispute_case_entries
                    WHERE case_id = ? AND kind = 'EVIDENCE_REQUEST')
                """)
            .params(c.id(), other, c.id())
            .query(Long.class)
            .single()
        > 0;
  }

  // --- helpers
  // -------------------------------------------------------------------------------------

  /** Filing window: open while the booking is not closed, then for the configured period. */
  private Instant deadline(BookingRef b) {
    if (b.closedAt() == null || b.status().equals("DISPUTED")) return null;
    return b.closedAt().plus(settings.lenientDuration(SystemSettings.Key.DISPUTE_FILING_DAYS));
  }

  static String path(DisputeStore.CaseRow c, String role) {
    return (role.equals("CUSTOMER") ? "/customer/disputes/" : "/worker/disputes/") + c.id();
  }

  private User participant(AuthenticatedUser principal) {
    if (principal == null) throw new ApiException(ErrorCode.UNAUTHORIZED);
    User user =
        users.findById(principal.id()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    if ((user.getRole() != Role.CUSTOMER && user.getRole() != Role.WORKER)
        || user.getRole() != principal.role()
        || user.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.FORBIDDEN);
    }
    if (user.getSessionVersion() != principal.sessionVersion()) {
      throw new ApiException(ErrorCode.INVALID_TOKEN);
    }
    return user;
  }

  private static Actor actor(User user, String role) {
    return role.equals("CUSTOMER") ? Actor.customer(user) : Actor.worker(user);
  }

  static DisputeCategory category(String value) {
    try {
      return DisputeCategory.valueOf(value);
    } catch (IllegalArgumentException | NullPointerException ex) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("category", "Chọn loại khiếu nại."));
    }
  }

  static String text(String value, int min, int max, String field) {
    String text = value == null ? "" : value.strip();
    if (text.length() < min || text.length() > max) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of(field, "Nhập %d–%d ký tự.".formatted(min, max)));
    }
    return text;
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
