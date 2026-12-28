package com.homerepair.worker.service;

import com.homerepair.audit.AdminAudit;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.enums.PaymentStatus;
import com.homerepair.booking.repository.BookingRepository;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.response.PageResponse;
import com.homerepair.finance.wallet.WalletStore;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.user.entity.User;
import com.homerepair.user.repository.UserRepository;
import com.homerepair.worker.dto.AdminApplicationDetailResponse;
import com.homerepair.worker.dto.AdminApplicationDetailResponse.ApplicationListItem;
import com.homerepair.worker.dto.AdminApplicationDetailResponse.WorkerAccount;
import com.homerepair.worker.dto.AdminApplicationSummaryResponse;
import com.homerepair.worker.dto.ApplicationResponse;
import com.homerepair.worker.dto.VerificationEventResponse;
import com.homerepair.worker.ekyc.EkycChecks;
import com.homerepair.worker.ekyc.EkycOutcome;
import com.homerepair.worker.ekyc.EkycService;
import com.homerepair.worker.entity.WorkerProfile;
import com.homerepair.worker.entity.WorkerVerificationApplication;
import com.homerepair.worker.entity.WorkerVerificationEvent;
import com.homerepair.worker.enums.VerificationAction;
import com.homerepair.worker.enums.VerificationStatus;
import com.homerepair.worker.repository.WorkerProfileRepository;
import com.homerepair.worker.repository.WorkerVerificationApplicationRepository;
import com.homerepair.worker.repository.WorkerVerificationEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Administrative review of verification applications. */
@Service
public class WorkerVerificationReviewService {

  public static final int MAX_PAGE_SIZE = 100;

  private final BookingRepository bookings;
  private final BusinessNotifications notifications;
  private final WorkerVerificationApplicationRepository applicationRepository;
  private final WorkerProfileRepository profileRepository;
  private final WorkerVerificationEventRepository eventRepository;
  private final UserRepository userRepository;
  private final WalletStore wallets;
  private final Clock clock;
  private final AdminAudit audit;
  private final WorkerServiceAreas areas;
  private final EkycChecks ekycChecks;
  private final EkycService ekyc;

  public WorkerVerificationReviewService(
      BusinessNotifications notifications,
      WorkerVerificationApplicationRepository applicationRepository,
      WorkerProfileRepository profileRepository,
      WorkerVerificationEventRepository eventRepository,
      UserRepository userRepository,
      WalletStore wallets,
      Clock clock,
      AdminAudit audit,
      WorkerServiceAreas areas,
      EkycChecks ekycChecks,
      EkycService ekyc,
      BookingRepository bookings) {
    this.bookings = bookings;
    this.ekycChecks = ekycChecks;
    this.ekyc = ekyc;
    this.areas = areas;
    this.notifications = notifications;
    this.applicationRepository = applicationRepository;
    this.profileRepository = profileRepository;
    this.eventRepository = eventRepository;
    this.userRepository = userRepository;
    this.wallets = wallets;
    this.clock = clock;
    this.audit = audit;
  }

  /** Lists the current application of each worker; pending ones oldest first, others newest. */
  @Transactional(readOnly = true)
  public PageResponse<AdminApplicationSummaryResponse> search(
      VerificationStatus status, String query, Long categoryId, int page, int size) {
    if (status == VerificationStatus.UNVERIFIED) {
      return new PageResponse<>(List.of(), page, size, 0, 0);
    }
    Sort sort =
        status == VerificationStatus.PENDING
            ? Sort.by("submittedAt").ascending()
            : Sort.by("submittedAt").descending();
    PageRequest pageable =
        PageRequest.of(
            Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE), sort.and(Sort.by("id")));
    return PageResponse.from(
        applicationRepository.searchCurrent(status, likePattern(query), categoryId, pageable),
        AdminApplicationSummaryResponse::from);
  }

  @Transactional(readOnly = true)
  public AdminApplicationDetailResponse detail(Long applicationId) {
    WorkerVerificationApplication application = getApplication(applicationId);
    WorkerProfile profile = application.getProfile();
    User worker = profile.getUser();
    boolean current =
        profile.getCurrentApplication() != null
            && profile.getCurrentApplication().getId().equals(application.getId());
    boolean effective =
        profile.getApprovedApplication() != null
            && profile.getApprovedApplication().getId().equals(application.getId());
    List<String> allowedActions =
        effective
            ? List.of("REVOKE")
            : current && application.getStatus() == VerificationStatus.PENDING
                ? List.of("APPROVE", "REJECT")
                : List.of();
    return new AdminApplicationDetailResponse(
        new WorkerAccount(
            worker.getId(),
            worker.getFullName(),
            worker.getEmail(),
            worker.getPhoneNumber(),
            worker.getStatus(),
            profile.getVerificationStatus(),
            worker.getCreatedAt()),
        ApplicationResponse.from(application, true),
        ekycChecks.find(applicationId).orElse(null),
        current,
        allowedActions,
        applicationRepository.findByProfileIdOrderBySubmittedAtDescIdDesc(profile.getId()).stream()
            .map(a -> new ApplicationListItem(a.getId(), a.getStatus(), a.getSubmittedAt()))
            .toList(),
        eventRepository.findByProfileIdOrderByCreatedAtAscIdAsc(profile.getId()).stream()
            .map(event -> VerificationEventResponse.from(event, true))
            .toList());
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public AdminApplicationDetailResponse approve(Long applicationId, Long adminId, String reason) {
    return decide(applicationId, adminId, VerificationAction.APPROVED, reason);
  }

  /** Runs a failed identity check again (each run is paid, so it is audited). */
  @Transactional
  public AdminApplicationDetailResponse retryEkyc(Long applicationId, Long adminId) {
    getApplication(applicationId);
    if (!ekyc.retryFailed(applicationId)) {
      throw new ApiException(ErrorCode.VERIFICATION_STATUS_CONFLICT);
    }
    audit.record(
        AdminAudit.Entry.of(
            adminId,
            "WORKER_EKYC_RETRY",
            AdminAudit.Category.VERIFICATION,
            "WORKER_APPLICATION",
            applicationId));
    return detail(applicationId);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public AdminApplicationDetailResponse reject(Long applicationId, Long adminId, String reason) {
    return decide(applicationId, adminId, VerificationAction.REJECTED, reason);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public AdminApplicationDetailResponse revoke(Long applicationId, Long adminId, String reason) {
    return decide(applicationId, adminId, VerificationAction.REVOKED, reason);
  }

  /**
   * Applies one decision. The worker profile row is locked before the application is loaded, so two
   * administrators deciding at the same time (or a decision racing a resubmission) are serialized;
   * the second one sees the updated status and fails with VERIFICATION_STATUS_CONFLICT. Callers run
   * with READ_COMMITTED so the reads after the lock see the latest committed state.
   */
  private AdminApplicationDetailResponse decide(
      Long applicationId, Long adminId, VerificationAction action, String reason) {
    Long profileId =
        applicationRepository
            .findProfileIdById(applicationId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    WorkerProfile profile =
        profileRepository
            .findByIdForUpdate(profileId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    WorkerVerificationApplication target =
        action == VerificationAction.REVOKED
            ? profile.getApprovedApplication()
            : profile.getCurrentApplication();
    if (target == null || !target.getId().equals(applicationId)) {
      throw new ApiException(ErrorCode.VERIFICATION_STATUS_CONFLICT);
    }
    WorkerVerificationApplication application = getApplication(applicationId);
    User admin =
        userRepository
            .findById(adminId)
            .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS);
    VerificationStatus from = application.getStatus();
    switch (action) {
      case APPROVED -> {
        application.approve(admin, now);
        requireReasonUnlessEkycPassed(applicationId, reason);
        areas.initializeFromApplication(profile, application.getServiceAreas());
        profile.approved(now);
        userRepository
            .findByIdForUpdate(profile.getUser().getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND))
            .changeFullName(application.getFullName());
        // Every approved worker has exactly one wallet (idempotent on re-approval).
        wallets.ensure(profile.getId());
      }
      case REJECTED -> {
        application.reject(admin, now, reason);
        profile.rejected();
      }
      case REVOKED -> {
        if (bookings.existsByWorkerIdAndStatusIn(
                profileId,
                List.of(
                    BookingStatus.CONFIRMED,
                    BookingStatus.ON_THE_WAY,
                    BookingStatus.ARRIVED,
                    BookingStatus.IN_PROGRESS,
                    BookingStatus.AWAITING_CONFIRMATION,
                    BookingStatus.DISPUTED))
            || bookings.existsByWorkerIdAndPaymentStatus(profileId, PaymentStatus.PENDING))
          throw new ApiException(ErrorCode.WORKER_HAS_OPEN_BOOKINGS);
        application.revoke(admin, now, reason);
        profile.revoked();
      }
      default -> throw new IllegalArgumentException("Not a decision: " + action);
    }
    ekycChecks.cancelUnfinished(applicationId);
    eventRepository.save(
        WorkerVerificationEvent.record(
            profile, application, action, from, application.getStatus(), reason, admin, now));
    notifications.verification(
        profile.getUser().getId(), adminId, applicationId, action.name(), now);
    audit.record(
        AdminAudit.Entry.of(
                adminId,
                "WORKER_VERIFICATION_" + action.name(),
                AdminAudit.Category.VERIFICATION,
                "WORKER_APPLICATION",
                applicationId)
            .reason(reason)
            .change(from.name(), application.getStatus().name())
            .outcome(action.name()));
    return detail(applicationId);
  }

  /** Applications without a check (eKYC disabled, or older ones) are approved as before. */
  private void requireReasonUnlessEkycPassed(Long applicationId, String reason) {
    boolean passed =
        ekycChecks
            .find(applicationId)
            .map(check -> check.outcome() == EkycOutcome.PASS)
            .orElse(true);
    if (!passed && (reason == null || reason.length() < 5)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("reason", "A reason is required because the identity check did not pass"));
    }
  }

  private WorkerVerificationApplication getApplication(Long applicationId) {
    return applicationRepository
        .findById(applicationId)
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  /** Turns free text into a LIKE pattern with '!' as escape character, or null. */
  static String likePattern(String query) {
    if (query == null || query.isBlank()) {
      return null;
    }
    String escaped = query.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_");
    return "%" + escaped + "%";
  }
}
