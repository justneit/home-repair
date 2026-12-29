package com.homerepair.quotation.service;

import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.service.WorkerSchedule;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.response.PageResponse;
import com.homerepair.finance.wallet.FinanceEligibility;
import com.homerepair.quotation.dto.JobResponses.Eligibility;
import com.homerepair.quotation.dto.JobResponses.JobDetail;
import com.homerepair.quotation.dto.JobResponses.JobSummary;
import com.homerepair.quotation.dto.QuotationForm;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.quotation.enums.JobSort;
import com.homerepair.quotation.enums.QuotedFilter;
import com.homerepair.quotation.repository.JobRepository;
import com.homerepair.quotation.repository.QuotationRepository;
import com.homerepair.quotation.service.WorkerEligibility.Issue;
import com.homerepair.quotation.service.WorkerEligibility.Worker;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicecategory.entity.ServiceCategory;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.entity.ServiceRequestAttachment;
import com.homerepair.servicerequest.enums.AttachmentMediaType;
import com.homerepair.servicerequest.enums.ScheduleType;
import com.homerepair.storage.FileStorageService;
import com.homerepair.worker.dto.CategorySummary;
import com.homerepair.worker.service.WorkerServiceAreas;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Worker job discovery. Lists only requests the worker matches (see {@link WorkerEligibility}).
 * Requests the worker has quoted stay accessible even when they no longer match, e.g. after the
 * worker became unavailable or the request was assigned or cancelled.
 */
@Service
@Transactional(readOnly = true)
public class JobDiscoveryService {

  static final int MAX_PAGE_SIZE = 50;

  /** A private attachment file served to a worker. */
  public record AttachmentContent(byte[] content, String contentType, String filename) {}

  /** Optional list filters; null values mean "any". */
  public record JobFilter(
      String query,
      Long categoryId,
      ScheduleType scheduleType,
      String provinceCode,
      QuotedFilter quoted,
      JobSort sort) {}

  private final WorkerSchedule schedule;
  private final Clock clock;
  private final FinanceEligibility finance;
  private final WorkerEligibility eligibility;
  private final JobRepository jobs;
  private final QuotationRepository quotations;
  private final WorkerServiceAreas areas;
  private final FileStorageService storage;

  public JobDiscoveryService(
      WorkerEligibility eligibility,
      JobRepository jobs,
      QuotationRepository quotations,
      WorkerServiceAreas areas,
      FileStorageService storage,
      WorkerSchedule schedule,
      Clock clock,
      FinanceEligibility finance) {
    this.schedule = schedule;
    this.clock = clock;
    this.finance = finance;
    this.eligibility = eligibility;
    this.jobs = jobs;
    this.quotations = quotations;
    this.areas = areas;
    this.storage = storage;
  }

  public Eligibility eligibility(AuthenticatedUser principal) {
    Worker worker = eligibility.signedIn(principal);
    List<Issue> issues = worker.generalIssues();
    if (!finance
        .blockers(worker.profileId(), finance.estimateCommission(QuotationForm.MIN_LABOR))
        .isEmpty()) issues.add(Issue.FINANCIAL_RESTRICTION);
    return new Eligibility(
        issues.isEmpty(),
        worker.profile().getAvailability(),
        worker.categories().stream()
            .filter(ServiceCategory::isActive)
            .sorted(
                Comparator.comparingInt(ServiceCategory::getDisplayOrder)
                    .thenComparing(ServiceCategory::getId))
            .map(CategorySummary::from)
            .toList(),
        areas.list(worker.profile(), null),
        issues);
  }

  public PageResponse<JobSummary> list(
      AuthenticatedUser principal, JobFilter filter, int page, int size) {
    Worker worker = eligibility.signedIn(principal);
    var pageable =
        PageRequest.of(
            Math.max(page, 0),
            Math.clamp(size, 1, MAX_PAGE_SIZE),
            (filter.sort() == null ? JobSort.RECOMMENDED : filter.sort()).sort());
    var categoryIds = worker.activeCategoryIds();
    if (!worker.generalIssues().isEmpty()
        || !finance
            .blockers(worker.profileId(), finance.estimateCommission(QuotationForm.MIN_LABOR))
            .isEmpty()
        || (filter.categoryId() != null && !categoryIds.contains(filter.categoryId()))) {
      return PageResponse.<ServiceRequest, JobSummary>from(
          Page.empty(pageable), request -> JobSummary.of(request, null, false));
    }
    var experienced = jobs.experienced(worker.profileId());
    var now = clock.instant();
    var local = now.atZone(ZoneId.of("Asia/Ho_Chi_Minh"));
    Page<ServiceRequest> result =
        jobs.discover(
            worker.profileId(),
            categoryIds,
            filter.categoryId(),
            filter.scheduleType(),
            blankToNull(filter.provinceCode()),
            Searches.likePattern(filter.query()),
            (filter.quoted() == null ? QuotedFilter.ALL : filter.quoted()).name(),
            now.minus(Duration.ofDays(1)),
            now.minus(Duration.ofDays(7)),
            local.toLocalDate(),
            excluded(worker.profileId(), categoryIds, now),
            filter.sort() == null || filter.sort() == JobSort.RECOMMENDED,
            experienced,
            pageable);
    Map<Long, Quotation> mine =
        result.isEmpty()
            ? Map.of()
            : quotations
                .findActiveForRequests(
                    worker.profileId(),
                    result.getContent().stream().map(ServiceRequest::getId).toList())
                .stream()
                .collect(
                    Collectors.toMap(
                        quotation -> quotation.getRequest().getId(), Function.identity()));
    return PageResponse.from(
        result,
        request ->
            JobSummary.of(
                request,
                mine.get(request.getId()),
                experienced.contains(request.getCategory().getId())));
  }

  // Before pagination, check only today's exact visits and dates touched by reservations.
  private Set<Long> excluded(Long worker, Set<Long> categories, Instant now) {
    var slots = schedule.reservations(Set.of(worker));
    var days = new HashSet<java.time.LocalDate>();
    days.add(now.atZone(Booking.VIETNAM).toLocalDate());
    for (var slot : slots) {
      var first =
          slot.startsAt().minus(Duration.ofMinutes(30)).atZone(Booking.VIETNAM).toLocalDate();
      var last = slot.endsAt().plus(Duration.ofMinutes(15)).atZone(Booking.VIETNAM).toLocalDate();
      first.datesUntil(last.plusDays(1)).forEach(days::add);
    }
    var excluded = new HashSet<Long>();
    for (var visit : jobs.visits(worker, categories, days)) {
      var start = Booking.instantOf(visit.date(), visit.time());
      if (!start.isAfter(now)
          || slots.stream().anyMatch(slot -> WorkerSchedule.overlaps(slot, start, 15)))
        excluded.add(visit.id());
    }
    return excluded;
  }

  public JobDetail get(AuthenticatedUser principal, Long id) {
    Worker worker = eligibility.signedIn(principal);
    ServiceRequest request = visible(worker, id);
    Quotation mine =
        quotations
            .findFirstByRequestIdAndWorkerIdOrderByIdDesc(id, worker.profileId())
            .orElse(null);
    boolean hasActive = mine != null && mine.isActive();
    Issue blocked = null;
    if (!hasActive) {
      blocked =
          request.getStatus().isOpenForQuotations()
              ? worker.issueFor(request, true)
              : Issue.REQUEST_CLOSED;
    }
    return JobDetail.of(
        request, mine, !hasActive && blocked == null, blocked, assignedTo(request, worker));
  }

  public AttachmentContent attachment(AuthenticatedUser principal, Long id, Long attachmentId) {
    Worker worker = eligibility.signedIn(principal);
    ServiceRequest request = visible(worker, id);
    boolean assigned = assignedTo(request, worker);
    ServiceRequestAttachment attachment =
        request.getAttachments().stream()
            .filter(candidate -> candidate.getId().equals(attachmentId))
            .filter(candidate -> assigned || candidate.getMediaType() == AttachmentMediaType.IMAGE)
            .findFirst()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    String extension =
        attachment.getContentType().substring(attachment.getContentType().indexOf('/') + 1);
    return new AttachmentContent(
        storage.read(attachment.getStorageKey()),
        attachment.getContentType(),
        "tep-dinh-kem-" + attachment.getId() + "." + extension);
  }

  /**
   * The request if the worker may see it: it is open and matches them while they are available, or
   * they have quoted it before. Everything else is 404, so nothing leaks about other requests.
   */
  private ServiceRequest visible(Worker worker, Long id) {
    ServiceRequest request =
        jobs.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    boolean discoverable =
        request.getStatus().isOpenForQuotations()
            && worker.available()
            && worker.matches(request, true);
    if (discoverable || quotations.existsByRequestIdAndWorkerId(id, worker.profileId())) {
      return request;
    }
    throw new ApiException(ErrorCode.NOT_FOUND);
  }

  private static boolean assignedTo(ServiceRequest request, Worker worker) {
    return request.isAssignedTo(worker.profileId());
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
