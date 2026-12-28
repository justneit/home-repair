package com.homerepair.booking.entity;

import com.homerepair.booking.enums.ActorRole;
import com.homerepair.booking.enums.AdjustmentStatus;
import com.homerepair.booking.enums.BookingAction;
import com.homerepair.booking.enums.BookingOperation;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.enums.ClosureReason;
import com.homerepair.booking.enums.PaymentStatus;
import com.homerepair.booking.enums.ReportStatus;
import com.homerepair.booking.enums.RescheduleStatus;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.servicerequest.entity.AddressSnapshot;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.enums.ServiceRequestStatus;
import com.homerepair.user.entity.User;
import com.homerepair.worker.entity.WorkerProfile;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The confirmed appointment and execution of an accepted quotation. Every status change goes
 * through a domain method that validates the transition, records who did it, when and why, and
 * keeps adjustments, reschedules and completion reports as history. Callers lock the request row
 * and then this row before calling a mutating method, and synchronize the request status afterwards
 * ({@link #requestStatus()}).
 *
 * <p>Prices: {@code laborCost}/{@code materialCost}/{@code agreedTotal} start as the accepted
 * quotation's estimate and change only when the customer approves an adjustment. The commission
 * rate of the quotation is preserved for the final settlement.
 */
@Entity
@Table(name = "bookings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Booking {

  /** Appointments are entered and shown in Vietnam time. */
  public static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

  /** How late the worker may be before the customer can report a no-show. */
  public static final Duration WORKER_NO_SHOW_GRACE = Duration.ofMinutes(30);

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "service_request_id", nullable = false, updatable = false)
  private ServiceRequest request;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "quotation_id", nullable = false, updatable = false)
  private Quotation quotation;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "worker_profile_id", nullable = false, updatable = false)
  private WorkerProfile worker;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "customer_id", nullable = false, updatable = false)
  private User customer;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 30)
  private BookingStatus status;

  @Column(name = "appointment_date", nullable = false)
  private LocalDate appointmentDate;

  @Column(name = "appointment_time", nullable = false)
  private LocalTime appointmentTime;

  @Column(name = "duration_minutes", nullable = false)
  private int durationMinutes;

  @Column(name = "starts_at", nullable = false)
  private Instant startsAt;

  @Column(name = "ends_at", nullable = false)
  private Instant endsAt;

  @Column(name = "labor_cost", nullable = false)
  private long laborCost;

  @Column(name = "material_cost", nullable = false)
  private long materialCost;

  /** Agreed in the quotation; payable only if the inspection happened and the repair did not. */
  @Column(name = "inspection_fee", updatable = false)
  private Long inspectionFee;

  @Column(name = "agreed_total", nullable = false)
  private long agreedTotal;

  /** 1 = the accepted quotation; increases with every approved adjustment. */
  @Column(name = "price_version", nullable = false)
  private int priceVersion;

  @Column(name = "commission_rate_bps", nullable = false, updatable = false)
  private int commissionRateBps;

  /** Address and contact copied from the request when the booking was created. */
  @Embedded private AddressSnapshot address;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "closure_reason", length = 30)
  private ClosureReason closureReason;

  @Column(name = "closure_note", length = 500)
  private String closureNote;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "closed_by_id")
  private User closedBy;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "closed_by_role", length = 20)
  private ActorRole closedByRole;

  @Column(name = "final_labor_cost")
  private Long finalLaborCost;

  @Column(name = "final_material_cost")
  private Long finalMaterialCost;

  @Column(name = "inspection_fee_charged")
  private Long inspectionFeeCharged;

  @Column(name = "final_total")
  private Long finalTotal;

  @Column(name = "commission_amount")
  private Long commissionAmount;

  @Column(name = "worker_proceeds")
  private Long workerProceeds;

  @Column(name = "payable_amount")
  private Long payableAmount;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "payment_status", nullable = false, length = 20)
  private PaymentStatus paymentStatus;

  @Column(name = "confirmed_at", nullable = false, updatable = false)
  private Instant confirmedAt;

  @Column(name = "departed_at")
  private Instant departedAt;

  @Column(name = "arrived_at")
  private Instant arrivedAt;

  private static final java.security.SecureRandom RANDOM = new java.security.SecureRandom();
  private Instant checkInAt;

  @Column(length = 6)
  private String arrivalCode;

  private Instant codeExpiresAt;
  private int codeFailures;

  public static final class InvalidCode extends ApiException {
    public InvalidCode() {
      super(ErrorCode.BOOKING_CODE_INVALID);
    }
  }

  private boolean canDepart(Instant now) {
    return !now.isBefore(startsAt.minus(Duration.ofHours(2)));
  }

  private boolean canReportAbsent(Instant now) {
    return checkInAt != null
        && !now.isBefore(checkInAt.plus(Duration.ofMinutes(15)))
        && !now.isBefore(startsAt.plus(Duration.ofMinutes(15)));
  }

  private boolean revisiting() {
    return status == BookingStatus.IN_PROGRESS
        && latestReport().filter(r -> r.getStatus() == ReportStatus.ISSUE_REPORTED).isPresent();
  }

  @Column(name = "started_at")
  private Instant startedAt;

  @Column(name = "completion_submitted_at")
  private Instant completionSubmittedAt;

  @Column(name = "customer_confirmed_at")
  private Instant customerConfirmedAt;

  @Column(name = "closed_at")
  private Instant closedAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  @Getter(AccessLevel.NONE)
  @OneToMany(mappedBy = "booking", cascade = CascadeType.PERSIST)
  @OrderBy("id")
  @BatchSize(size = 50)
  private List<BookingEvent> events = new ArrayList<>();

  @Getter(AccessLevel.NONE)
  @OneToMany(mappedBy = "booking", cascade = CascadeType.PERSIST)
  @OrderBy("id")
  @BatchSize(size = 50)
  private List<BookingAdjustment> adjustments = new ArrayList<>();

  @Getter(AccessLevel.NONE)
  @OneToMany(mappedBy = "booking", cascade = CascadeType.PERSIST)
  @OrderBy("id")
  @BatchSize(size = 50)
  private List<BookingReschedule> reschedules = new ArrayList<>();

  @Getter(AccessLevel.NONE)
  @OneToMany(mappedBy = "booking", cascade = CascadeType.PERSIST)
  @OrderBy("id")
  @BatchSize(size = 50)
  private List<CompletionReport> reports = new ArrayList<>();

  /**
   * Creates the confirmed booking of a just-accepted quotation. {@code commissionRateBps} is the
   * rate of the financial policy in force now; it is preserved for the whole booking.
   */
  public static Booking confirm(
      Quotation quotation, int commissionRateBps, Actor actor, Instant now) {
    ServiceRequest request = quotation.getRequest();
    Booking booking = new Booking();
    booking.request = request;
    booking.quotation = quotation;
    booking.worker = quotation.getWorker();
    booking.customer = request.getCustomer();
    booking.status = BookingStatus.CONFIRMED;
    booking.schedule(
        quotation.getAppointmentDate(),
        quotation.getAppointmentTime(),
        quotation.getDurationMinutes());
    booking.laborCost = quotation.getLaborCost();
    booking.materialCost = quotation.getMaterialCost();
    booking.inspectionFee = quotation.getInspectionFee();
    booking.agreedTotal = quotation.getEstimatedTotal();
    booking.priceVersion = 1;
    booking.commissionRateBps = commissionRateBps;
    booking.address = request.getAddress().copy();
    booking.paymentStatus = PaymentStatus.NOT_DUE;
    booking.confirmedAt = now;
    booking.updatedAt = now;
    booking.record(BookingAction.CREATED, null, null, actor, now);
    return booking;
  }

  /** Start of an appointment given in Vietnam local time. */
  public static Instant instantOf(LocalDate date, LocalTime time) {
    return LocalDateTime.of(date, time).atZone(VIETNAM).toInstant();
  }

  // --- worker progress -------------------------------------------------------------------------

  private boolean canRequestContact(ActorRole role, Instant now) {
    return status.isBeforeExecution()
        && !now.isBefore(startsAt.minus(Duration.ofMinutes(30)))
        && events.stream()
            .noneMatch(e ->
                e.getAction() == BookingAction.CONTACT_REQUESTED
                    && e.getActorRole() == role
                    && e.getCreatedAt().isAfter(now.minus(Duration.ofMinutes(15))));
  }

  public void expirePendingReschedule(Instant now) {
    pendingReschedule()
        .filter(r -> r.expiredAt(now))
        .ifPresent(r -> {
          r.respond(RescheduleStatus.EXPIRED, null, "Hết thời hạn phản hồi", now);
          touch(now);
          record(
              BookingAction.RESCHEDULE_EXPIRED,
              status,
              "Giữ lịch hẹn đã xác nhận",
              Actor.system(),
              now);
        });
  }

  public void expireUnusedAppointment(Instant now) {
    if (status != BookingStatus.CONFIRMED
        || pendingReschedule().isPresent()
        || now.isBefore(endsAt.plus(Duration.ofHours(24)))) return;
    close(
        BookingStatus.CANCELLED,
        ClosureReason.INACTIVE,
        BookingAction.CANCELLED,
        "Quá 24 giờ sau khi kết thúc lịch hẹn mà thợ chưa xuất phát",
        Actor.system(),
        now);
  }

  public void requestContact(Actor actor, Instant now) {
    if (!canRequestContact(actor.role(), now))
      throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
    touch(now);
    record(BookingAction.CONTACT_REQUESTED, status, null, actor, now);
  }

  public void depart(Actor actor, Instant now) {
    requireStatus(BookingStatus.CONFIRMED);
    if (pendingReschedule().isPresent()) {
      throw new ApiException(ErrorCode.BOOKING_RESCHEDULE_PENDING);
    }
    if (!canDepart(now)) throw new ApiException(ErrorCode.BOOKING_ACTION_TOO_EARLY);
    departedAt = now;
    transition(BookingStatus.ON_THE_WAY, BookingAction.DEPARTED, null, actor, now);
  }

  public void arrive(String code, Actor actor, Instant now) {
    requireStatus(BookingStatus.ON_THE_WAY);
    if (code == null) {
      if (codeExpiresAt != null && now.isBefore(codeExpiresAt))
        throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
      if (checkInAt == null) checkInAt = now;
      arrivalCode = String.valueOf(100000 + RANDOM.nextInt(900000));
      codeExpiresAt = now.plus(Duration.ofMinutes(15));
      codeFailures = 0;
      touch(now);
      record(BookingAction.CHECKED_IN, status, null, actor, now);
      return;
    }
    if (arrivalCode == null || !now.isBefore(codeExpiresAt) || codeFailures >= 5)
      throw new InvalidCode();
    if (!arrivalCode.equals(code)) {
      codeFailures++;
      throw new InvalidCode();
    }
    arrivalCode = null;
    codeExpiresAt = null;
    arrivedAt = now;
    transition(BookingStatus.ARRIVED, BookingAction.ARRIVED, null, actor, now);
  }

  /** Starts (or, after an issue report, continues) the work under the approved price. */
  public void startWork(Actor actor, Instant now) {
    requireStatus(BookingStatus.ARRIVED);
    requireNoPendingAdjustment();
    startedAt = now;
    transition(BookingStatus.IN_PROGRESS, BookingAction.WORK_STARTED, null, actor, now);
  }

  // --- price adjustments -----------------------------------------------------------------------

  public BookingAdjustment proposeAdjustment(
      long labor, long material, String reason, Actor actor, Instant now) {
    requireStatus(BookingStatus.ARRIVED, BookingStatus.IN_PROGRESS);
    requireNoPendingAdjustment();
    if (pendingReschedule().isPresent())
      throw new ApiException(ErrorCode.BOOKING_RESCHEDULE_PENDING);
    if (labor == laborCost && material == materialCost) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("laborCost", "Giá đề xuất trùng với giá đang áp dụng."));
    }
    var adjustment =
        new BookingAdjustment(
            this, adjustments.size() + 1, labor, material, reason, actor.user(), now);
    adjustments.add(adjustment);
    touch(now);
    record(
        BookingAction.ADJUSTMENT_PROPOSED,
        status,
        "#%d: %s".formatted(adjustment.getProposalNumber(), reason),
        actor,
        now);
    return adjustment;
  }

  /** The customer approves: the proposed price replaces the agreed price. */
  public void approveAdjustment(Long adjustmentId, Actor actor, Instant now) {
    BookingAdjustment adjustment = pendingAdjustment(adjustmentId);
    adjustment.decide(AdjustmentStatus.APPROVED, actor.user(), null, now);
    laborCost = adjustment.getLaborCost();
    materialCost = adjustment.getMaterialCost();
    agreedTotal = adjustment.getTotal();
    priceVersion++;
    touch(now);
    record(
        BookingAction.ADJUSTMENT_APPROVED,
        status,
        "#" + adjustment.getProposalNumber(),
        actor,
        now);
  }

  /**
   * The customer rejects; the worker may continue under the existing price, re-propose, or stop.
   */
  public void rejectAdjustment(Long adjustmentId, String note, Actor actor, Instant now) {
    BookingAdjustment adjustment = pendingAdjustment(adjustmentId);
    adjustment.decide(AdjustmentStatus.REJECTED, actor.user(), note, now);
    touch(now);
    record(
        BookingAction.ADJUSTMENT_REJECTED,
        status,
        "#%d: %s".formatted(adjustment.getProposalNumber(), note),
        actor,
        now);
  }

  public void withdrawAdjustment(Long adjustmentId, Actor actor, Instant now) {
    BookingAdjustment adjustment = pendingAdjustment(adjustmentId);
    adjustment.decide(AdjustmentStatus.WITHDRAWN, actor.user(), null, now);
    touch(now);
    record(
        BookingAction.ADJUSTMENT_WITHDRAWN,
        status,
        "#" + adjustment.getProposalNumber(),
        actor,
        now);
  }

  // --- rescheduling ----------------------------------------------------------------------------

  /** Either party proposes a new date/time (same duration) before the worker sets out. */
  public BookingReschedule proposeReschedule(
      LocalDate date, LocalTime time, String reason, Actor actor, Instant now) {
    if (!revisiting()) requireStatus(BookingStatus.CONFIRMED);
    requireNoPendingAdjustment();
    if (pendingReschedule().isPresent()) {
      throw new ApiException(ErrorCode.BOOKING_RESCHEDULE_PENDING);
    }
    if (date.equals(appointmentDate) && time.equals(appointmentTime)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("date", "Thời gian mới trùng với lịch hẹn hiện tại."));
    }
    var reschedule = new BookingReschedule(this, actor, date, time, durationMinutes, reason, now);
    reschedules.add(reschedule);
    touch(now);
    record(BookingAction.RESCHEDULE_PROPOSED, status, reason, actor, now);
    return reschedule;
  }

  /** The other party accepts; the caller has checked the worker's schedule for conflicts. */
  public void acceptReschedule(Long rescheduleId, Actor actor, Instant now) {
    if (!revisiting()) requireStatus(BookingStatus.CONFIRMED);
    BookingReschedule reschedule = pendingRescheduleFromOtherParty(rescheduleId, actor);
    if (reschedule.expiredAt(now)) throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
    reschedule.respond(RescheduleStatus.ACCEPTED, actor.user(), null, now);
    schedule(reschedule.getProposedDate(), reschedule.getProposedTime(), durationMinutes);
    touch(now);
    record(BookingAction.RESCHEDULE_ACCEPTED, status, null, actor, now);
  }

  public void rejectReschedule(Long rescheduleId, String note, Actor actor, Instant now) {
    BookingReschedule reschedule = pendingRescheduleFromOtherParty(rescheduleId, actor);
    reschedule.respond(RescheduleStatus.REJECTED, actor.user(), note, now);
    touch(now);
    record(BookingAction.RESCHEDULE_REJECTED, status, note, actor, now);
  }

  public void withdrawReschedule(Long rescheduleId, Actor actor, Instant now) {
    BookingReschedule reschedule =
        pendingReschedule()
            .filter(candidate -> candidate.getId().equals(rescheduleId))
            .filter(candidate -> candidate.getProposedByRole() == actor.role())
            .orElseThrow(() -> new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT));
    reschedule.respond(RescheduleStatus.WITHDRAWN, actor.user(), null, now);
    touch(now);
    record(BookingAction.RESCHEDULE_WITHDRAWN, status, null, actor, now);
  }

  /** The pending reschedule if it was proposed by the other party, for the conflict check. */
  public BookingReschedule pendingRescheduleFromOtherParty(Long rescheduleId, Actor actor) {
    return pendingReschedule()
        .filter(candidate -> candidate.getId().equals(rescheduleId))
        .filter(candidate -> candidate.getProposedByRole() != actor.role())
        .orElseThrow(() -> new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT));
  }

  // --- completion ------------------------------------------------------------------------------

  public CompletionReport submitCompletion(
      CompletionReport.Content content, Actor actor, Instant now) {
    requireStatus(BookingStatus.IN_PROGRESS);
    if (pendingReschedule().isPresent())
      throw new ApiException(ErrorCode.BOOKING_RESCHEDULE_PENDING);
    requireNoPendingAdjustment();
    if (revisiting() && now.isBefore(startsAt))
      throw new ApiException(ErrorCode.BOOKING_ACTION_TOO_EARLY);
    var report = new CompletionReport(this, content, actor.user(), now);
    reports.add(report);
    completionSubmittedAt = now;
    transition(
        BookingStatus.AWAITING_CONFIRMATION, BookingAction.COMPLETION_SUBMITTED, null, actor, now);
    return report;
  }

  /**
   * The customer confirms the repair results. The final amount is the approved price; commission is
   * estimated on labor only with the preserved rate. Nothing is collected here.
   */
  public void confirmCompletion(Actor actor, Instant now) {
    requireStatus(BookingStatus.AWAITING_CONFIRMATION);
    currentReport().review(ReportStatus.CONFIRMED, actor.user(), null, now);
    customerConfirmedAt = now;
    settle(laborCost, materialCost, null);
    transition(
        BookingStatus.AWAITING_PAYMENT, BookingAction.COMPLETION_CONFIRMED, null, actor, now);
  }

  /** The customer reports unresolved issues; the worker continues and submits a new report. */
  public void reportIssue(String feedback, Actor actor, Instant now) {
    requireStatus(BookingStatus.AWAITING_CONFIRMATION);
    currentReport().review(ReportStatus.ISSUE_REPORTED, actor.user(), feedback, now);
    transition(BookingStatus.IN_PROGRESS, BookingAction.ISSUE_REPORTED, feedback, actor, now);
  }

  // --- exceptional endings ---------------------------------------------------------------------

  /** Cancellation by either party before the work starts (no fees are charged automatically). */
  public void cancel(String reason, Actor actor, Instant now) {
    if (!status.isBeforeExecution()) {
      throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
    }
    close(
        BookingStatus.CANCELLED,
        actor.role() == ActorRole.WORKER
            ? ClosureReason.WORKER_CANCELLED
            : ClosureReason.CUSTOMER_CANCELLED,
        BookingAction.CANCELLED,
        reason,
        actor,
        now);
  }

  /**
   * No-show report. The worker waits 15 minutes after both check-in and appointment time; the
   * customer reports a worker who has not arrived 30 minutes after the appointment.
   */
  public void reportNoShow(String reason, Actor actor, Instant now) {
    if (actor.role() == ActorRole.WORKER) {
      requireStatus(BookingStatus.ON_THE_WAY);
      if (!canReportAbsent(now)) {
        throw new ApiException(ErrorCode.BOOKING_ACTION_TOO_EARLY);
      }
      requireNoPendingAdjustment();
      close(
          BookingStatus.CANCELLED,
          ClosureReason.CUSTOMER_NO_SHOW,
          BookingAction.NO_SHOW_REPORTED,
          reason,
          actor,
          now);
    } else {
      if (!status.isBeforeExecution()) {
        throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
      }
      if (now.isBefore(startsAt.plus(WORKER_NO_SHOW_GRACE))) {
        throw new ApiException(ErrorCode.BOOKING_ACTION_TOO_EARLY);
      }
      close(
          BookingStatus.CANCELLED,
          ClosureReason.WORKER_NO_SHOW,
          BookingAction.NO_SHOW_REPORTED,
          reason,
          actor,
          now);
    }
  }

  /**
   * Stops the service after the inspection. Worker: {@code UNABLE_TO_REPAIR}, or {@code
   * ADJUSTMENT_REJECTED} when the customer rejected the latest adjustment. Customer: {@code
   * CUSTOMER_DECLINED} while the worker is on site and has not started. The agreed inspection fee
   * becomes payable only when the customer explicitly declines.
   */
  public void terminate(ClosureReason reason, String note, Actor actor, Instant now) {
    switch (reason) {
      case UNABLE_TO_REPAIR -> {
        requireRole(actor, ActorRole.WORKER);
        requireStatus(BookingStatus.ARRIVED, BookingStatus.IN_PROGRESS);
      }
      case ADJUSTMENT_REJECTED -> {
        requireRole(actor, ActorRole.WORKER);
        requireStatus(BookingStatus.ARRIVED, BookingStatus.IN_PROGRESS);
        boolean lastRejected =
            !adjustments.isEmpty()
                && adjustments.getLast().getStatus() == AdjustmentStatus.REJECTED;
        if (!lastRejected) {
          throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
        }
      }
      case CUSTOMER_DECLINED -> {
        requireRole(actor, ActorRole.CUSTOMER);
        requireStatus(BookingStatus.ARRIVED);
      }
      default -> throw new ApiException(ErrorCode.VALIDATION_ERROR);
    }
    close(BookingStatus.TERMINATED, reason, BookingAction.TERMINATED, note, actor, now);
    if (reason.chargesInspectionFee() && inspectionFee != null && inspectionFee > 0) {
      settle(inspectionFee, 0, inspectionFee);
    } else {
      paymentStatus = PaymentStatus.NOT_REQUIRED;
    }
  }

  /** Either party opens a dispute once the worker is on site. Not resolved automatically. */
  public void openDispute(String reason, Actor actor, Instant now) {
    requireStatus(
        BookingStatus.ARRIVED, BookingStatus.IN_PROGRESS, BookingStatus.AWAITING_CONFIRMATION);
    if (status == BookingStatus.AWAITING_CONFIRMATION) {
      currentReport().review(ReportStatus.CLOSED, actor.user(), null, now);
    }
    close(
        BookingStatus.DISPUTED,
        ClosureReason.DISPUTE,
        BookingAction.DISPUTE_OPENED,
        reason,
        actor,
        now);
    paymentStatus = PaymentStatus.NOT_DUE;
  }

  // --- payment (finance module) ----------------------------------------------------------------

  /**
   * The finance module verified the full payment. A confirmed repair becomes {@code COMPLETED}; a
   * terminated booking with an inspection fee keeps its status and is marked paid.
   */
  public void completePayment(Actor actor, Instant now) {
    if (paymentStatus != PaymentStatus.PENDING) {
      throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
    }
    paymentStatus = PaymentStatus.PAID;
    if (status == BookingStatus.AWAITING_PAYMENT) {
      closedAt = now;
      transition(BookingStatus.COMPLETED, BookingAction.PAYMENT_COMPLETED, null, actor, now);
    } else if (status == BookingStatus.TERMINATED) {
      touch(now);
      record(BookingAction.PAYMENT_COMPLETED, status, null, actor, now);
    } else {
      throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
    }
  }

  /**
   * A payment dispute resolution changed what is payable. {@code inspectionOnly} charges only the
   * given amount as inspection fee. A zero amount waives the payment (no transaction is created).
   */
  public void reviseSettlement(
      long labor, long material, boolean inspectionOnly, String note, Actor actor, Instant now) {
    if (paymentStatus != PaymentStatus.PENDING
        || (status != BookingStatus.AWAITING_PAYMENT && status != BookingStatus.TERMINATED)) {
      throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
    }
    if (labor + material == 0) {
      waive(note, actor, now);
      return;
    }
    applySettlement(labor, material, inspectionOnly);
    touch(now);
    record(BookingAction.SETTLEMENT_REVISED, status, note, actor, now);
  }

  /**
   * An administrator cancels a booking that has not been carried out yet (before execution), for
   * example after suspending an account. No fee is charged; the request can be reopened.
   */
  public void cancelByAdmin(String reason, Actor actor, Instant now) {
    requireRole(actor, ActorRole.ADMIN);
    if (!status.isBeforeExecution()) {
      throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
    }
    close(
        BookingStatus.CANCELLED,
        ClosureReason.ADMIN_CANCELLED,
        BookingAction.ADMIN_CANCELLED,
        reason,
        actor,
        now);
  }

  /**
   * A dispute decision lets the worker continue or correct the service: the booking returns to the
   * stage it was in when the dispute was opened (a submitted report must be submitted again).
   */
  public void resumeAfterDispute(String note, Actor actor, Instant now) {
    requireRole(actor, ActorRole.ADMIN);
    requireStatus(BookingStatus.DISPUTED);
    BookingStatus before =
        events.reversed().stream()
            .filter(e -> e.getAction() == BookingAction.DISPUTE_OPENED)
            .map(BookingEvent::getFromStatus)
            .findFirst()
            .orElse(BookingStatus.IN_PROGRESS);
    BookingStatus target =
        before == BookingStatus.ARRIVED ? BookingStatus.ARRIVED : BookingStatus.IN_PROGRESS;
    closureReason = null;
    closureNote = null;
    closedBy = null;
    closedByRole = null;
    closedAt = null;
    paymentStatus = PaymentStatus.NOT_DUE;
    transition(target, BookingAction.SERVICE_RESUMED, note, actor, now);
  }

  /**
   * A dispute decision approves ending the service without payment (legitimate cancellation after
   * the worker was on site). Nothing is charged.
   */
  public void terminateAfterDispute(String note, Actor actor, Instant now) {
    requireRole(actor, ActorRole.ADMIN);
    requireStatus(BookingStatus.DISPUTED);
    paymentStatus = PaymentStatus.NOT_REQUIRED;
    transition(BookingStatus.TERMINATED, BookingAction.DISPUTE_RESOLVED, note, actor, now);
  }

  /** An administrator resolves an open dispute by fixing the final payable amount. */
  public void resolveDispute(
      long labor, long material, boolean inspectionOnly, String note, Actor actor, Instant now) {
    requireStatus(BookingStatus.DISPUTED);
    if (labor + material == 0) {
      paymentStatus = PaymentStatus.NOT_REQUIRED;
      transition(BookingStatus.COMPLETED, BookingAction.DISPUTE_RESOLVED, note, actor, now);
      return;
    }
    applySettlement(labor, material, inspectionOnly);
    transition(BookingStatus.AWAITING_PAYMENT, BookingAction.DISPUTE_RESOLVED, note, actor, now);
  }

  private void waive(String note, Actor actor, Instant now) {
    finalLaborCost = 0L;
    finalMaterialCost = 0L;
    inspectionFeeCharged = null;
    finalTotal = 0L;
    commissionAmount = 0L;
    workerProceeds = 0L;
    payableAmount = 0L;
    paymentStatus = PaymentStatus.NOT_REQUIRED;
    if (status == BookingStatus.AWAITING_PAYMENT) {
      closedAt = now;
      transition(BookingStatus.COMPLETED, BookingAction.PAYMENT_WAIVED, note, actor, now);
    } else {
      touch(now);
      record(BookingAction.PAYMENT_WAIVED, status, note, actor, now);
    }
  }

  private void applySettlement(long labor, long material, boolean inspectionOnly) {
    if (labor < 0 || material < 0 || (inspectionOnly && material != 0)) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR);
    }
    settle(labor, material, inspectionOnly ? labor : null);
  }

  // --- derived state ---------------------------------------------------------------------------

  /** The request status matching this booking. */
  public ServiceRequestStatus requestStatus() {
    if (status == BookingStatus.CANCELLED
        && closureReason != null
        && closureReason.releasesRequest()) {
      return ServiceRequestStatus.WORKER_CANCELLED;
    }
    return status.requestStatus();
  }

  public Optional<BookingAdjustment> pendingAdjustment() {
    return adjustments.stream().filter(BookingAdjustment::isPending).findFirst();
  }

  public Optional<BookingReschedule> pendingReschedule() {
    return reschedules.stream().filter(BookingReschedule::isPending).findFirst();
  }

  public Optional<CompletionReport> latestReport() {
    return reports.isEmpty() ? Optional.empty() : Optional.of(reports.getLast());
  }

  /** Estimated commission on the currently approved labor cost (materials excluded). */
  public long estimatedCommission() {
    return Quotation.Pricing.of(laborCost, materialCost, commissionRateBps).commissionAmount();
  }

  /** What the given party can do now. The domain methods re-validate every action. */
  public Set<BookingOperation> operationsFor(ActorRole role, Instant now) {
    Set<BookingOperation> ops = EnumSet.noneOf(BookingOperation.class);
    boolean adjustmentPending = pendingAdjustment().isPresent();
    var reschedule = pendingReschedule();
    if (status == BookingStatus.CONFIRMED || (revisiting() && !adjustmentPending)) {
      if (reschedule.isEmpty()) {
        ops.add(BookingOperation.PROPOSE_RESCHEDULE);
      } else if (reschedule.get().getProposedByRole() == role) {
        ops.add(BookingOperation.WITHDRAW_RESCHEDULE);
      } else {
        ops.add(BookingOperation.RESPOND_RESCHEDULE);
      }
    }
    if (status.isBeforeExecution()) {
      ops.add(BookingOperation.CANCEL);
      if (canRequestContact(role, now)) ops.add(BookingOperation.REQUEST_CONTACT);
    }
    boolean disputable =
        status == BookingStatus.ARRIVED
            || status == BookingStatus.IN_PROGRESS
            || status == BookingStatus.AWAITING_CONFIRMATION;
    if (disputable) {
      ops.add(BookingOperation.OPEN_DISPUTE);
    }
    if (role == ActorRole.WORKER) {
      switch (status) {
        case CONFIRMED -> {
          if (reschedule.isEmpty() && canDepart(now)) ops.add(BookingOperation.DEPART);
        }
        case ON_THE_WAY -> {
          ops.add(BookingOperation.ARRIVE);
          if (canReportAbsent(now)) ops.add(BookingOperation.REPORT_CUSTOMER_NO_SHOW);
        }
        case ARRIVED -> {
          if (!adjustmentPending) {
            ops.add(BookingOperation.START_WORK);
            ops.add(BookingOperation.PROPOSE_ADJUSTMENT);
          }
          ops.add(BookingOperation.TERMINATE);
        }
        case IN_PROGRESS -> {
          if (!adjustmentPending && reschedule.isEmpty()) {
            if (!revisiting() || !now.isBefore(startsAt))
              ops.add(BookingOperation.SUBMIT_COMPLETION);
            ops.add(BookingOperation.PROPOSE_ADJUSTMENT);
          }
          ops.add(BookingOperation.TERMINATE);
        }
        default -> {}
      }
      if (adjustmentPending) ops.add(BookingOperation.WITHDRAW_ADJUSTMENT);
    } else if (role == ActorRole.CUSTOMER) {
      if (adjustmentPending) ops.add(BookingOperation.RESPOND_ADJUSTMENT);
      if (status.isBeforeExecution() && !now.isBefore(startsAt.plus(WORKER_NO_SHOW_GRACE))) {
        ops.add(BookingOperation.REPORT_WORKER_NO_SHOW);
      }
      if (status == BookingStatus.ARRIVED) ops.add(BookingOperation.DECLINE_REPAIR);
      if (status == BookingStatus.AWAITING_CONFIRMATION) {
        ops.add(BookingOperation.CONFIRM_COMPLETION);
        ops.add(BookingOperation.REPORT_ISSUE);
      }
    }
    return ops;
  }

  public List<BookingEvent> getEvents() {
    return Collections.unmodifiableList(events);
  }

  public List<BookingAdjustment> getAdjustments() {
    return Collections.unmodifiableList(adjustments);
  }

  public List<BookingReschedule> getReschedules() {
    return Collections.unmodifiableList(reschedules);
  }

  public List<CompletionReport> getReports() {
    return Collections.unmodifiableList(reports);
  }

  /**
   * Recomputes the UTC start/end from the local appointment as Hibernate reads it. Bookings
   * backfilled by SQL cannot derive the instant reliably (the stored TIME value depends on the JVM
   * time zone), so they are realigned once at startup. Returns whether anything changed.
   */
  public boolean realignSchedule() {
    Instant start = instantOf(appointmentDate, appointmentTime);
    Instant end = start.plus(Duration.ofMinutes(durationMinutes));
    if (start.equals(startsAt) && end.equals(endsAt)) {
      return false;
    }
    startsAt = start;
    endsAt = end;
    return true;
  }

  // --- internals -------------------------------------------------------------------------------

  private void schedule(LocalDate date, LocalTime time, int minutes) {
    appointmentDate = date;
    appointmentTime = time;
    durationMinutes = minutes;
    startsAt = instantOf(date, time);
    endsAt = startsAt.plus(Duration.ofMinutes(minutes));
  }

  /** Fixes the final amounts. {@code inspection} is set when only the inspection fee is due. */
  private void settle(long labor, long material, Long inspection) {
    var pricing = Quotation.Pricing.of(labor, material, commissionRateBps);
    finalLaborCost = labor;
    finalMaterialCost = material;
    inspectionFeeCharged = inspection;
    finalTotal = pricing.estimatedTotal();
    commissionAmount = pricing.commissionAmount();
    workerProceeds = pricing.workerProceeds();
    payableAmount = finalTotal;
    paymentStatus = PaymentStatus.PENDING;
  }

  private void close(
      BookingStatus target,
      ClosureReason reason,
      BookingAction action,
      String note,
      Actor actor,
      Instant now) {
    pendingAdjustment()
        .ifPresent(
            adjustment -> adjustment.decide(AdjustmentStatus.CANCELLED, actor.user(), null, now));
    pendingReschedule()
        .ifPresent(
            reschedule -> reschedule.respond(RescheduleStatus.CANCELLED, actor.user(), null, now));
    closureReason = reason;
    closureNote = note;
    closedBy = actor.user();
    closedByRole = actor.role();
    closedAt = now;
    if (target == BookingStatus.CANCELLED) {
      paymentStatus = PaymentStatus.NOT_REQUIRED;
    }
    arrivalCode = null;
    codeExpiresAt = null;
    transition(target, action, note, actor, now);
  }

  private BookingAdjustment pendingAdjustment(Long adjustmentId) {
    return pendingAdjustment()
        .filter(adjustment -> adjustment.getId().equals(adjustmentId))
        .orElseThrow(() -> new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT));
  }

  private CompletionReport currentReport() {
    return latestReport()
        .filter(CompletionReport::isSubmitted)
        .orElseThrow(() -> new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT));
  }

  private void requireNoPendingAdjustment() {
    if (pendingAdjustment().isPresent()) {
      throw new ApiException(ErrorCode.BOOKING_ADJUSTMENT_PENDING);
    }
  }

  private void requireStatus(BookingStatus... allowed) {
    for (BookingStatus candidate : allowed) {
      if (candidate == status) {
        return;
      }
    }
    throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
  }

  private static void requireRole(Actor actor, ActorRole role) {
    if (actor.role() != role) {
      throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
    }
  }

  private void transition(
      BookingStatus target, BookingAction action, String note, Actor actor, Instant now) {
    if (!status.canTransitionTo(target)) {
      throw new ApiException(ErrorCode.BOOKING_STATUS_CONFLICT);
    }
    BookingStatus from = status;
    status = target;
    touch(now);
    record(action, from, note, actor, now);
  }

  private void touch(Instant now) {
    updatedAt = now;
  }

  private void record(
      BookingAction action, BookingStatus from, String note, Actor actor, Instant now) {
    events.add(new BookingEvent(this, action, from, note, actor, now));
  }
}
