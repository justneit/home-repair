package com.homerepair.booking.service;

import com.homerepair.booking.dto.BookingForms;
import com.homerepair.booking.dto.BookingResponses.WorkerOverview;
import com.homerepair.booking.dto.BookingResponses.WorkerSummary;
import com.homerepair.booking.dto.BookingResponses.WorkerView;
import com.homerepair.booking.entity.Actor;
import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.entity.CompletionPhoto;
import com.homerepair.booking.entity.CompletionReport;
import com.homerepair.booking.enums.ActorRole;
import com.homerepair.booking.enums.BookingScope;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.enums.ClosureReason;
import com.homerepair.booking.enums.PhotoPhase;
import com.homerepair.booking.repository.BookingRepository;
import com.homerepair.booking.service.CustomerBookingService.PhotoContent;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.response.PageResponse;
import com.homerepair.quotation.service.Searches;
import com.homerepair.quotation.service.WorkerEligibility;
import com.homerepair.quotation.service.WorkerEligibility.Worker;
import com.homerepair.security.AuthenticatedUser;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Worker side of bookings: the schedule and service execution. Only the assigned worker sees a
 * booking (others get 404). Unavailable workers keep full access to their existing bookings; a
 * revoked verification or an inactive account blocks all worker endpoints (security rule).
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class WorkerBookingService {

  static final int MAX_PAGE_SIZE = 100;
  static final int MAX_RANGE_DAYS = 62;

  /** Optional list filters; null values mean "any". */
  public record BookingFilter(
      BookingScope scope,
      List<BookingStatus> statuses,
      String query,
      LocalDate from,
      LocalDate to) {}

  private final WorkerEligibility eligibility;
  private final BookingRepository bookings;
  private final BookingWorkflow workflow;
  private final BookingPhotos photos;

  public WorkerBookingService(
      WorkerEligibility eligibility,
      BookingRepository bookings,
      BookingWorkflow workflow,
      BookingPhotos photos) {
    this.eligibility = eligibility;
    this.bookings = bookings;
    this.workflow = workflow;
    this.photos = photos;
  }

  /**
   * The worker's bookings. Upcoming and active jobs are ordered by appointment (soonest first),
   * history by appointment (latest first). {@code from}/{@code to} (inclusive, Vietnam dates)
   * select a calendar range of at most 62 days.
   */
  @Transactional(readOnly = true)
  public PageResponse<WorkerSummary> list(
      AuthenticatedUser principal, BookingFilter filter, int page, int size) {
    Worker worker = eligibility.signedIn(principal);
    BookingScope scope = filter.scope() == null ? BookingScope.ALL : filter.scope();
    Set<BookingStatus> statuses = EnumSet.noneOf(BookingStatus.class);
    statuses.addAll(scope.statuses());
    if (filter.statuses() != null && !filter.statuses().isEmpty()) {
      statuses.retainAll(filter.statuses());
    }
    Instant from = filter.from() == null ? null : startOf(filter.from());
    Instant to = filter.to() == null ? null : startOf(filter.to().plusDays(1));
    if (from != null
        && to != null
        && (!to.isAfter(from) || filter.to().isAfter(filter.from().plusDays(MAX_RANGE_DAYS)))) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("to", "Khoảng thời gian không hợp lệ."));
    }
    boolean descending = scope == BookingScope.HISTORY;
    var pageable =
        PageRequest.of(
            Math.max(page, 0),
            Math.clamp(size, 1, MAX_PAGE_SIZE),
            descending
                ? Sort.by(Sort.Order.desc("startsAt"), Sort.Order.desc("id"))
                : Sort.by(Sort.Order.asc("startsAt"), Sort.Order.asc("id")));
    if (statuses.isEmpty()) {
      return PageResponse.from(Page.<Booking>empty(pageable), WorkerSummary::of);
    }
    return PageResponse.from(
        bookings.search(
            worker.profileId(), statuses, from, to, Searches.likePattern(filter.query()), pageable),
        WorkerSummary::of);
  }

  /** Counts per tab and the number of today's appointments that still go ahead. */
  @Transactional(readOnly = true)
  public WorkerOverview overview(AuthenticatedUser principal) {
    Worker worker = eligibility.signedIn(principal);
    Map<BookingStatus, Long> counts = new LinkedHashMap<>();
    for (Object[] row : bookings.countByStatus(worker.profileId())) {
      counts.put((BookingStatus) row[0], (Long) row[1]);
    }
    LocalDate today = LocalDate.now(workflow.clock().withZone(Booking.VIETNAM));
    long todayCount =
        bookings
            .search(
                worker.profileId(),
                BookingStatus.BLOCKING_SCHEDULE,
                startOf(today),
                startOf(today.plusDays(1)),
                null,
                PageRequest.of(0, 1))
            .getTotalElements();
    return new WorkerOverview(
        sum(counts, BookingStatus.UPCOMING),
        sum(counts, BookingStatus.ACTIVE),
        sum(counts, BookingStatus.HISTORY),
        todayCount);
  }

  @Transactional(readOnly = true)
  public WorkerView get(AuthenticatedUser principal, Long id) {
    Worker worker = eligibility.signedIn(principal);
    return view(own(worker, id));
  }

  public WorkerView depart(AuthenticatedUser principal, Long id) {
    return change(principal, id, (booking, actor, now) -> booking.depart(actor, now));
  }

  @Transactional(isolation = Isolation.READ_COMMITTED, noRollbackFor = Booking.InvalidCode.class)
  public WorkerView arrive(AuthenticatedUser principal, Long id, String code) {
    return change(principal, id, (booking, actor, now) -> booking.arrive(code, actor, now));
  }

  public WorkerView startWork(AuthenticatedUser principal, Long id) {
    return change(principal, id, (booking, actor, now) -> booking.startWork(actor, now));
  }

  public WorkerView proposeAdjustment(
      AuthenticatedUser principal, Long id, BookingForms.Adjustment form, MultipartFile evidence) {
    return change(
        principal,
        id,
        (booking, actor, now) ->
            photos.evidence(
                booking.proposeAdjustment(
                    form.laborCost(), form.materialCost(), form.reason().strip(), actor, now),
                evidence));
  }

  public WorkerView withdrawAdjustment(AuthenticatedUser principal, Long id, Long adjustmentId) {
    return change(
        principal,
        id,
        (booking, actor, now) -> booking.withdrawAdjustment(adjustmentId, actor, now));
  }

  public WorkerView proposeReschedule(
      AuthenticatedUser principal, Long id, BookingForms.Reschedule form) {
    return change(
        principal,
        id,
        (booking, actor, now) -> {
          var time = form.time().truncatedTo(ChronoUnit.MINUTES);
          workflow.validateAppointment(booking, form.date(), time);
          booking.proposeReschedule(form.date(), time, form.reason().strip(), actor, now);
        });
  }

  public WorkerView acceptReschedule(AuthenticatedUser principal, Long id, Long rescheduleId) {
    return change(
        principal,
        id,
        (booking, actor, now) -> workflow.acceptReschedule(booking, rescheduleId, actor, now));
  }

  public WorkerView rejectReschedule(
      AuthenticatedUser principal, Long id, Long rescheduleId, String note) {
    return change(
        principal,
        id,
        (booking, actor, now) ->
            booking.rejectReschedule(rescheduleId, BookingWorkflow.clean(note), actor, now));
  }

  public WorkerView withdrawReschedule(AuthenticatedUser principal, Long id, Long rescheduleId) {
    return change(
        principal,
        id,
        (booking, actor, now) -> booking.withdrawReschedule(rescheduleId, actor, now));
  }

  /**
   * Submits the repair results with optional before/after photos; the customer then confirms or
   * reports issues. Files are validated before anything is stored.
   */
  public WorkerView submitCompletion(
      AuthenticatedUser principal,
      Long id,
      BookingForms.Completion form,
      List<MultipartFile> before,
      List<MultipartFile> after) {
    Map<String, String> errors = new LinkedHashMap<>();
    var beforeFiles = photos.validate(before, "beforePhotos", errors);
    var afterFiles = photos.validate(after, "afterPhotos", errors);
    if (!errors.isEmpty()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, errors);
    }
    var content =
        new CompletionReport.Content(
            form.workSummary().strip(),
            BookingWorkflow.clean(form.notes()),
            BookingWorkflow.clean(form.warrantyInfo()));
    return change(
        principal,
        id,
        (booking, actor, now) -> {
          CompletionReport report = booking.submitCompletion(content, actor, now);
          photos.store(report, PhotoPhase.BEFORE, beforeFiles, now);
          photos.store(report, PhotoPhase.AFTER, afterFiles, now);
        });
  }

  public WorkerView cancel(AuthenticatedUser principal, Long id, String reason) {
    return change(
        principal, id, (booking, actor, now) -> booking.cancel(reason.strip(), actor, now));
  }

  /** Reports that the customer was not there at the appointment (worker on site). */
  public WorkerView requestContact(AuthenticatedUser principal, Long id) {
    return change(principal, id, (booking, actor, now) -> booking.requestContact(actor, now));
  }

  public WorkerView reportNoShow(AuthenticatedUser principal, Long id, String reason) {
    return change(
        principal, id, (booking, actor, now) -> booking.reportNoShow(reason.strip(), actor, now));
  }

  public WorkerView terminate(AuthenticatedUser principal, Long id, BookingForms.Termination form) {
    if (form.type() != ClosureReason.UNABLE_TO_REPAIR
        && form.type() != ClosureReason.ADJUSTMENT_REJECTED) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("type", "Lý do dừng dịch vụ không hợp lệ."));
    }
    return change(
        principal,
        id,
        (booking, actor, now) -> booking.terminate(form.type(), form.reason().strip(), actor, now));
  }

  public WorkerView dispute(AuthenticatedUser principal, Long id, String reason) {
    return change(
        principal, id, (booking, actor, now) -> booking.openDispute(reason.strip(), actor, now));
  }

  @Transactional(readOnly = true)
  public PhotoContent photo(AuthenticatedUser principal, Long id, Long photoId) {
    Worker worker = eligibility.signedIn(principal);
    Booking booking = own(worker, id);
    CompletionPhoto photo = CustomerBookingService.findPhoto(booking, photoId);
    return new PhotoContent(
        photos.read(photo), photo.getContentType(), CustomerBookingService.filename(photo));
  }

  private interface Change {
    void apply(Booking booking, Actor actor, Instant now);
  }

  private WorkerView change(AuthenticatedUser principal, Long id, Change change) {
    Worker worker = eligibility.signedIn(principal);
    Long requestId =
        bookings
            .findRequestIdForWorker(id, worker.profileId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    Actor actor = Actor.worker(worker.user());
    return view(
        workflow.change(requestId, id, actor, (booking, now) -> change.apply(booking, actor, now)));
  }

  private Booking own(Worker worker, Long id) {
    return bookings
        .findByIdAndWorkerId(id, worker.profileId())
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private WorkerView view(Booking booking) {
    return WorkerView.of(booking, booking.operationsFor(ActorRole.WORKER, workflow.now()));
  }

  private static Instant startOf(LocalDate date) {
    return date.atStartOfDay(Booking.VIETNAM).toInstant();
  }

  private static long sum(Map<BookingStatus, Long> counts, Collection<BookingStatus> statuses) {
    return statuses.stream().mapToLong(status -> counts.getOrDefault(status, 0L)).sum();
  }
}
