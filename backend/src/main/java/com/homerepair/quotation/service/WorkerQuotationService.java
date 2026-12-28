package com.homerepair.quotation.service;

import com.homerepair.booking.service.WorkerSchedule;
import com.homerepair.chat.ChatBusinessEvents;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.response.PageResponse;
import com.homerepair.finance.policy.FinancePolicyService;
import com.homerepair.finance.wallet.FinanceEligibility;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.quotation.dto.QuotationForm;
import com.homerepair.quotation.dto.QuotationResponses.PricingPolicy;
import com.homerepair.quotation.dto.QuotationResponses.WorkerDetail;
import com.homerepair.quotation.dto.QuotationResponses.WorkerSummary;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.quotation.enums.QuotationStatus;
import com.homerepair.quotation.repository.JobRepository;
import com.homerepair.quotation.repository.QuotationRepository;
import com.homerepair.quotation.service.WorkerEligibility.Worker;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.service.ServiceRequestService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Worker side of quotations. Every change locks the request row first and then reads the quotation
 * with a locking read, so it serializes with acceptance and cancellation and never acts on stale
 * state.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class WorkerQuotationService {

  static final int MAX_APPOINTMENT_DAYS = 60;
  static final int MAX_PAGE_SIZE = 50;

  private final ChatBusinessEvents chat;
  private final BusinessNotifications notifications;
  private final WorkerEligibility eligibility;
  private final JobRepository jobs;
  private final QuotationRepository quotations;
  private final FinancePolicyService policies;
  private final FinanceEligibility finance;
  private final WorkerSchedule schedule;
  private final Clock clock;

  public WorkerQuotationService(
      ChatBusinessEvents chat,
      BusinessNotifications notifications,
      WorkerEligibility eligibility,
      JobRepository jobs,
      QuotationRepository quotations,
      FinancePolicyService policies,
      FinanceEligibility finance,
      WorkerSchedule schedule,
      Clock clock) {
    this.chat = chat;
    this.notifications = notifications;
    this.eligibility = eligibility;
    this.jobs = jobs;
    this.quotations = quotations;
    this.policies = policies;
    this.finance = finance;
    this.schedule = schedule;
    this.clock = clock;
  }

  public PricingPolicy pricing() {
    return new PricingPolicy(policies.current().commissionRate(), "LABOR");
  }

  @Transactional(readOnly = true)
  public PageResponse<WorkerSummary> list(
      AuthenticatedUser principal, QuotationStatus status, int page, int size) {
    Worker worker = eligibility.signedIn(principal);
    var pageable =
        PageRequest.of(
            Math.max(page, 0),
            Math.clamp(size, 1, MAX_PAGE_SIZE),
            Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id")));
    return PageResponse.from(
        quotations.findForWorker(worker.profileId(), status, pageable), WorkerSummary::of);
  }

  @Transactional(readOnly = true)
  public WorkerDetail get(AuthenticatedUser principal, Long id) {
    Worker worker = eligibility.signedIn(principal);
    return WorkerDetail.of(
        quotations
            .findByIdAndWorkerId(id, worker.profileId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND)));
  }

  /**
   * Submits a quotation for a request the worker matches. Requests the worker cannot discover are
   * reported as missing (404); an unavailable worker gets 403 WORKER_UNAVAILABLE.
   */
  public WorkerDetail submit(AuthenticatedUser principal, Long requestId, QuotationForm form) {
    Worker worker = eligibility.signedIn(principal);
    ServiceRequest request =
        jobs.findByIdForUpdate(requestId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    if (!worker.matches(request, true)) {
      throw new ApiException(ErrorCode.NOT_FOUND);
    }
    if (!worker.available()) {
      throw new ApiException(ErrorCode.WORKER_UNAVAILABLE);
    }
    request.requireOpenForQuotations();
    if (quotations.findActive(requestId, worker.profileId()).isPresent()) {
      throw new ApiException(ErrorCode.QUOTATION_ALREADY_SUBMITTED);
    }
    Quotation.Terms terms = terms(form, worker);
    // A worker over the debt limit, with overdue debt or without capacity for the estimated
    // commission cannot quote (409 WORKER_FINANCIALLY_RESTRICTED).
    finance.require(worker.profileId(), finance.estimateCommission(terms.laborCost()));
    Quotation quotation =
        Quotation.submit(
            request,
            worker.profile(),
            terms,
            policies.current().commissionRateBps(),
            worker.user(),
            now());
    request.quotationActivated();
    quotations.saveAndFlush(quotation);
    chat.quotationSubmitted(quotation);
    notifications.quotation(
        quotation, true, "submitted", "Có báo giá mới", quotation.getSubmittedAt());
    return WorkerDetail.of(quotation);
  }

  /** Edits an active quotation of an open request; the revision increases. */
  public WorkerDetail update(AuthenticatedUser principal, Long id, QuotationForm form) {
    Worker worker = eligibility.signedIn(principal);
    Quotation quotation = lockOwn(worker, id);
    quotation.getRequest().requireOpenForQuotations();
    if (!quotation.isActive()) {
      throw new ApiException(ErrorCode.QUOTATION_STATUS_CONFLICT);
    }
    Instant at = now();
    Quotation.Terms terms = terms(form, worker);
    finance.require(worker.profileId(), finance.estimateCommission(terms.laborCost()));
    quotation.revise(terms, policies.current().commissionRateBps(), worker.user(), at);
    notifications.quotation(quotation, true, "updated", "Báo giá đã được cập nhật", at);
    quotations.flush();
    return WorkerDetail.of(quotation);
  }

  public WorkerDetail withdraw(AuthenticatedUser principal, Long id, String reason) {
    Worker worker = eligibility.signedIn(principal);
    Quotation quotation = lockOwn(worker, id);
    quotation.withdraw(
        reason == null || reason.isBlank() ? null : reason.strip(), worker.user(), now());
    quotation.getRequest().quotationDeactivated();
    chat.quotationChanged(quotation);
    notifications.quotation(
        quotation, true, "withdrawn", "Thợ đã rút báo giá", quotation.getUpdatedAt());
    quotations.flush();
    return WorkerDetail.of(quotation);
  }

  /** Locks the request, then the worker's quotation (same order as acceptance). */
  private Quotation lockOwn(Worker worker, Long id) {
    Long requestId =
        quotations
            .findRequestId(id, worker.profileId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    jobs.findByIdForUpdate(requestId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    return quotations
        .findByIdForUpdate(id)
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  /**
   * Validates the form. The appointment may not overlap one of the worker's confirmed bookings, so
   * customers are not offered times the worker cannot keep (acceptance re-checks it).
   */
  private Quotation.Terms terms(QuotationForm form, Worker worker) {
    Map<String, String> errors = new LinkedHashMap<>();
    LocalDateTime local = LocalDateTime.now(clock.withZone(ServiceRequestService.VIETNAM));
    var time = form.appointmentTime().truncatedTo(ChronoUnit.MINUTES);
    var appointment = LocalDateTime.of(form.appointmentDate(), time);
    if (appointment.isBefore(local.plusMinutes(30))) {
      errors.put("appointmentDate", "Vui lòng đặt lịch trước ít nhất 30 phút.");
    } else if (form.appointmentDate().isAfter(local.toLocalDate().plusDays(MAX_APPOINTMENT_DAYS))) {
      errors.put(
          "appointmentDate", "Chỉ có thể hẹn trong vòng " + MAX_APPOINTMENT_DAYS + " ngày tới.");
    }
    if (!errors.containsKey("appointmentDate")
        && schedule.conflicts(
            worker.profileId(),
            form.appointmentDate(),
            time,
            form.estimatedDurationMinutes(),
            null)) {
      errors.put("appointmentDate", "Bạn đã có lịch hẹn khác trùng hoặc cách ca này dưới 15 phút.");
    }
    if (form.estimatedDurationMinutes() % 15 != 0) {
      errors.put("estimatedDurationMinutes", "Thời gian thực hiện tính theo bước 15 phút.");
    }
    if (!errors.isEmpty()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, errors);
    }
    String notes = form.notes() == null || form.notes().isBlank() ? null : form.notes().strip();
    return new Quotation.Terms(
        form.laborCost(),
        form.materialCost() == null ? 0 : form.materialCost(),
        form.inspectionFee() == null || form.inspectionFee() == 0 ? null : form.inspectionFee(),
        form.approach().strip(),
        form.appointmentDate(),
        time,
        form.estimatedDurationMinutes(),
        notes);
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
