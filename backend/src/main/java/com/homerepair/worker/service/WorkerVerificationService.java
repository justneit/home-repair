package com.homerepair.worker.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import com.homerepair.worker.dto.ApplicationFiles;
import com.homerepair.worker.dto.ApplicationResponse;
import com.homerepair.worker.dto.CategorySummary;
import com.homerepair.worker.dto.VerificationEventResponse;
import com.homerepair.worker.dto.WorkerApplicationRequest;
import com.homerepair.worker.dto.WorkerProfileResponse;
import com.homerepair.worker.dto.WorkerVerificationOverviewResponse;
import com.homerepair.worker.ekyc.EkycChecks;
import com.homerepair.worker.ekyc.EkycStatus;
import com.homerepair.worker.entity.WorkerProfile;
import com.homerepair.worker.entity.WorkerVerificationApplication;
import com.homerepair.worker.enums.DocumentType;
import com.homerepair.worker.enums.VerificationStatus;
import com.homerepair.worker.repository.WorkerProfileRepository;
import com.homerepair.worker.repository.WorkerVerificationEventRepository;
import com.homerepair.worker.service.ApplicationSubmissionService.PreparedApplication;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** The signed-in worker's own verification: status, history and (re)submission. */
@Service
public class WorkerVerificationService {

  private static final Set<EkycStatus> UNFINISHED =
      EnumSet.of(EkycStatus.QUEUED, EkycStatus.RUNNING);

  private final UserRepository userRepository;
  private final WorkerProfileRepository profileRepository;
  private final WorkerVerificationEventRepository eventRepository;
  private final ApplicationSubmissionService submissionService;
  private final WorkerServiceAreas areas;
  private final EkycChecks ekycChecks;

  public WorkerVerificationService(
      UserRepository userRepository,
      WorkerProfileRepository profileRepository,
      WorkerVerificationEventRepository eventRepository,
      ApplicationSubmissionService submissionService,
      WorkerServiceAreas areas,
      EkycChecks ekycChecks) {
    this.ekycChecks = ekycChecks;
    this.userRepository = userRepository;
    this.profileRepository = profileRepository;
    this.eventRepository = eventRepository;
    this.submissionService = submissionService;
    this.areas = areas;
  }

  @Transactional(readOnly = true)
  public WorkerVerificationOverviewResponse overview(Long userId) {
    User user = requireWorker(userId);
    WorkerProfile profile = profileRepository.findByUserId(userId).orElse(null);
    if (profile == null) {
      return new WorkerVerificationOverviewResponse(
          VerificationStatus.UNVERIFIED, true, user.getFullName(), null, false, List.of());
    }
    WorkerVerificationApplication current = profile.getCurrentApplication();
    List<VerificationEventResponse> history =
        eventRepository.findByProfileIdOrderByCreatedAtAscIdAsc(profile.getId()).stream()
            .map(event -> VerificationEventResponse.from(event, false))
            .toList();
    return new WorkerVerificationOverviewResponse(
        profile.getVerificationStatus(),
        profile.canSubmit(),
        user.getFullName(),
        current == null ? null : ApplicationResponse.from(current, false),
        current != null
            && ekycChecks
                .find(current.getId())
                .filter(c -> UNFINISHED.contains(c.status()))
                .isPresent(),
        history);
  }

  /**
   * Submits a new application, including revisions to an approved profile. The profile row lock
   * serializes submissions with administrative decisions.
   */
  @Transactional(isolation = Isolation.READ_COMMITTED)
  public WorkerVerificationOverviewResponse submit(
      Long userId, WorkerApplicationRequest request, ApplicationFiles files) {
    User user = requireWorker(userId);
    WorkerProfile profile =
        profileRepository
            .findByUserIdForUpdate(userId)
            .orElseGet(() -> profileRepository.saveAndFlush(WorkerProfile.createUnverified(user)));
    if (!profile.canSubmit()) {
      throw new ApiException(ErrorCode.VERIFICATION_STATUS_CONFLICT);
    }
    PreparedApplication prepared =
        submissionService.prepare(request.toData(), files, profile.getCurrentApplication());
    submissionService.submit(profile, user, prepared);
    return overview(userId);
  }

  /** Professional profile; only reachable by approved workers (enforced by SecurityConfig). */
  @Transactional(readOnly = true)
  public WorkerProfileResponse profile(Long userId) {
    WorkerProfile profile =
        profileRepository
            .findByUserId(userId)
            .filter(p -> p.getVerificationStatus() == VerificationStatus.APPROVED)
            .orElseThrow(() -> new ApiException(ErrorCode.WORKER_VERIFICATION_REQUIRED));
    WorkerVerificationApplication application = profile.getApprovedApplication();
    return new WorkerProfileResponse(
        application.getFullName(),
        profile.getVerificationStatus(),
        profile.getApprovedAt(),
        application.getYearsOfExperience(),
        profile.getProfessionalIntroduction() == null
            ? application.getIntroduction()
            : profile.getProfessionalIntroduction(),
        application.getCategories().stream()
            .filter(c -> c.isActive())
            .sorted(Comparator.comparingInt(c -> c.getDisplayOrder()))
            .map(CategorySummary::from)
            .toList(),
        areas.list(profile, application).stream().map(area -> area.name()).toList(),
        application.getDocuments().stream()
            .filter(d -> d.getDocumentType() == DocumentType.PROFILE_PHOTO)
            .map(d -> d.getId())
            .findFirst()
            .orElse(null));
  }

  private User requireWorker(Long userId) {
    return userRepository
        .findById(userId)
        .filter(user -> user.getRole() == Role.WORKER && user.getStatus() == AccountStatus.ACTIVE)
        .orElseThrow(() -> new ApiException(ErrorCode.FORBIDDEN));
  }
}
