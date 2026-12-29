package com.homerepair.quotation.service;

import com.homerepair.booking.service.WorkerSchedule;
import com.homerepair.chat.ChatBusinessEvents;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.customer.service.CustomerAccountAccess;
import com.homerepair.finance.payment.CustomerPaymentPolicy;
import com.homerepair.finance.wallet.FinanceEligibility;
import com.homerepair.matching.MatchingModel;
import com.homerepair.matching.MatchingModel.Match;
import com.homerepair.matching.MatchingService;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.quotation.dto.QuotationResponses.CustomerView;
import com.homerepair.quotation.dto.QuotationResponses.WorkerInfo;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.quotation.enums.QuotationClosedReason;
import com.homerepair.quotation.enums.QuotationSort;
import com.homerepair.quotation.enums.QuotationStatus;
import com.homerepair.quotation.event.QuotationAccepted;
import com.homerepair.quotation.repository.QuotationRepository;
import com.homerepair.quotation.service.WorkerEligibility.Issue;
import com.homerepair.quotation.service.WorkerEligibility.Worker;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.repository.ServiceRequestRepository;
import com.homerepair.worker.entity.WorkerProfile;
import com.homerepair.worker.repository.WorkerProfileRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer side of quotations: comparing the quotations of an own request and accepting one.
 * Withdrawn quotations are not shown to the customer.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CustomerQuotationService {

  private static final Set<QuotationStatus> VISIBLE =
      Set.of(QuotationStatus.SUBMITTED, QuotationStatus.ACCEPTED, QuotationStatus.CLOSED);

  private final ChatBusinessEvents chat;
  private final BusinessNotifications notifications;
  private final CustomerAccountAccess accounts;
  private final ServiceRequestRepository requests;
  private final QuotationRepository quotations;
  private final WorkerProfileRepository profiles;
  private final WorkerEligibility eligibility;
  private final WorkerSchedule schedule;
  private final ApplicationEventPublisher events;
  private final FinanceEligibility finance;
  private final CustomerPaymentPolicy payments;
  private final Clock clock;
  private final MatchingService matching;

  public CustomerQuotationService(
      ChatBusinessEvents chat,
      BusinessNotifications notifications,
      CustomerAccountAccess accounts,
      ServiceRequestRepository requests,
      QuotationRepository quotations,
      WorkerProfileRepository profiles,
      WorkerEligibility eligibility,
      WorkerSchedule schedule,
      ApplicationEventPublisher events,
      FinanceEligibility finance,
      CustomerPaymentPolicy payments,
      Clock clock,
      MatchingService matching) {
    this.matching = matching;
    this.chat = chat;
    this.notifications = notifications;
    this.accounts = accounts;
    this.requests = requests;
    this.quotations = quotations;
    this.profiles = profiles;
    this.eligibility = eligibility;
    this.schedule = schedule;
    this.events = events;
    this.finance = finance;
    this.payments = payments;
    this.clock = clock;
  }

  @Transactional(isolation = Isolation.REPEATABLE_READ)
  public List<CustomerView> list(AuthenticatedUser principal, Long requestId, QuotationSort sort) {
    var owner = accounts.read(principal);
    ServiceRequest request =
        requests
            .findByIdAndCustomerId(requestId, owner.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    var items = quotations.findByRequestIdAndStatusIn(requestId, VISIBLE);
    var ranking = matching.rank(request, items, true);
    var scores = ranking.all().stream().collect(Collectors.toMap(Match::quotationId, m -> m));
    Long best = ranking.top().isEmpty() ? null : ranking.top().getFirst().quotationId();
    return items.stream()
        .map(q -> {
          var worker = eligibility.of(q.getWorker());
          // Ranked rows already passed the bulk checks. For excluded rows preserve the
          // original acceptance rules and report the specific reason if blocked.
          Issue reason =
              !q.isActive() || scores.containsKey(q.getId()) ? null : issue(q, request, worker);
          return CustomerView.of(
              q,
              WorkerInfo.of(worker),
              q.isActive() && request.getStatus().isOpenForQuotations() && reason == null,
              reason,
              scores.get(q.getId()),
              q.getId().equals(best));
        })
        .sorted(order(sort))
        .toList();
  }

  /**
   * Accepts a quotation atomically: re-validates the request status, the reviewed revision and the
   * worker's eligibility, assigns the worker, freezes the accepted quotation, closes all competing
   * ones and creates the confirmed booking (no further worker confirmation). Lock order: customer,
   * request, quotations, worker profile; the booking module checks the worker's schedule while the
   * profile is locked, so overlapping acceptances for one worker are serialized.
   */
  public CustomerView accept(
      AuthenticatedUser principal, Long requestId, Long quotationId, int revision) {
    var owner = accounts.lock(principal);
    ServiceRequest request =
        requests
            .findByIdAndCustomerIdForUpdate(requestId, owner.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    request.requireLive(clock.instant());
    payments.requireEligible(owner.getId());
    List<Quotation> active =
        quotations.findByRequestAndStatusForUpdate(requestId, QuotationStatus.SUBMITTED);
    Quotation chosen =
        active.stream()
            .filter(quotation -> quotation.getId().equals(quotationId))
            .findFirst()
            .orElseThrow(() -> notActive(requestId, quotationId));
    if (chosen.getRevision() != revision) {
      throw new ApiException(ErrorCode.QUOTATION_CHANGED);
    }
    WorkerProfile profile =
        profiles
            .findByIdForUpdate(chosen.getWorker().getId())
            .orElseThrow(() -> new ApiException(ErrorCode.QUOTATION_WORKER_INELIGIBLE));
    if (eligibility.of(profile).issueFor(request, false) != null) {
      throw new ApiException(ErrorCode.QUOTATION_WORKER_INELIGIBLE);
    }
    // Re-checked with the wallet locked when the booking is created (commission reservation).
    finance.require(profile.getId(), finance.estimateCommission(chosen.getLaborCost()));

    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    if (chosen.expired(now)) throw new ApiException(ErrorCode.QUOTATION_EXPIRED);
    for (Quotation competing : active) {
      if (competing != chosen) {
        competing.close(QuotationClosedReason.ANOTHER_ACCEPTED, owner, now);
        chat.quotationChanged(competing);
        notifications.quotation(
            competing, false, "closed", "Báo giá đã đóng vì khách hàng chọn thợ khác", now);
      }
    }
    chosen.accept(owner, now);
    chat.quotationChanged(chosen);
    request.assignWorker(profile, chosen.getId(), owner, now);
    // Creates the booking in this transaction (BOOKING_SCHEDULE_CONFLICT rolls everything back).
    events.publishEvent(new QuotationAccepted(chosen, owner, now));
    quotations.flush();
    return view(chosen);
  }

  public CustomerView reject(
      AuthenticatedUser principal, Long requestId, Long quotationId, int revision) {
    var owner = accounts.lock(principal);
    ServiceRequest request =
        requests
            .findByIdAndCustomerIdForUpdate(requestId, owner.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    request.requireLive(clock.instant());
    Quotation quote =
        quotations.findByRequestAndStatusForUpdate(requestId, QuotationStatus.SUBMITTED).stream()
            .filter(item -> item.getId().equals(quotationId))
            .findFirst()
            .orElseThrow(() -> notActive(requestId, quotationId));
    if (quote.getRevision() != revision) throw new ApiException(ErrorCode.QUOTATION_CHANGED);
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    quote.close(QuotationClosedReason.CUSTOMER_REJECTED, owner, now);
    request.quotationDeactivated();
    chat.quotationChanged(quote);
    notifications.quotation(quote, false, "rejected", "Khách hàng đã từ chối báo giá", now);
    quotations.flush();
    return view(quote);
  }

  /** 404 for quotations of other requests or withdrawn ones; 409 if it exists but is not active. */
  private ApiException notActive(Long requestId, Long quotationId) {
    return quotations
        .findById(quotationId)
        .filter(quotation -> quotation.getRequest().getId().equals(requestId))
        .filter(quotation -> VISIBLE.contains(quotation.getStatus()))
        .map(quotation -> new ApiException(ErrorCode.QUOTATION_STATUS_CONFLICT))
        .orElseGet(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  private CustomerView view(Quotation quotation) {
    return CustomerView.of(
        quotation, WorkerInfo.of(eligibility.of(quotation.getWorker())), false, null, null, false);
  }

  private Issue issue(Quotation quotation, ServiceRequest request, Worker worker) {
    Issue issue =
        quotation.isActive() && (request.due(clock.instant()) || quotation.expired(clock.instant()))
            ? Issue.EXPIRED
            : quotation.isActive() ? worker.issueFor(request, false) : null;
    if (issue == null
        && quotation.isActive()
        && schedule.conflicts(
            worker.profileId(),
            quotation.getAppointmentDate(),
            quotation.getAppointmentTime(),
            quotation.getDurationMinutes(),
            null)) {
      issue = Issue.SCHEDULE_CONFLICT;
    }
    if (issue == null
        && quotation.isActive()
        && !finance
            .blockers(worker.profileId(), finance.estimateCommission(quotation.getLaborCost()))
            .isEmpty()) {
      issue = Issue.FINANCIAL_RESTRICTION;
    }
    return issue;
  }

  private static Comparator<CustomerView> order(QuotationSort sort) {
    Comparator<CustomerView> acceptedFirst =
        Comparator.comparing(quotation -> quotation.status() != QuotationStatus.ACCEPTED);
    Comparator<CustomerView> activeFirst =
        Comparator.comparing(quotation -> quotation.status() != QuotationStatus.SUBMITTED);
    Comparator<CustomerView> byChoice =
        switch (sort == null ? QuotationSort.PRICE : sort) {
          case RECOMMENDED ->
              Comparator.comparing(CustomerView::match, Comparator.nullsLast(MatchingModel.ORDER));
          case DISTANCE ->
              Comparator.comparing(
                  q -> q.match() == null ? null : q.match().distanceKm(),
                  Comparator.nullsLast(Comparator.naturalOrder()));
          case EXPERIENCE ->
              Comparator.comparingInt(
                      (CustomerView q) -> q.match() == null ? -1 : q.match().completed())
                  .reversed();
          case RATING ->
              Comparator.comparing(
                  q -> q.match() == null ? null : q.match().rating(),
                  Comparator.nullsLast(Comparator.reverseOrder()));
          case PRICE ->
              Comparator.comparingLong((CustomerView q) -> q.price().estimatedTotal())
                  .thenComparing(CustomerView::submittedAt);
          case APPOINTMENT ->
              Comparator.comparing((CustomerView q) -> q.appointment().date())
                  .thenComparing(q -> q.appointment().time())
                  .thenComparingLong((CustomerView q) -> q.price().estimatedTotal());
          case NEWEST -> Comparator.comparing(CustomerView::submittedAt).reversed();
        };
    return acceptedFirst
        .thenComparing(activeFirst)
        .thenComparing(byChoice)
        .thenComparing(CustomerView::id);
  }
}
