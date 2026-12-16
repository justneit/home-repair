package com.homerepair.worker.service;

import com.homerepair.auth.dto.UserResponse;
import com.homerepair.auth.service.EmailVerificationService;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import com.homerepair.worker.dto.ApplicationFiles;
import com.homerepair.worker.dto.WorkerRegistrationRequest;
import com.homerepair.worker.entity.WorkerProfile;
import com.homerepair.worker.repository.WorkerProfileRepository;
import com.homerepair.worker.service.ApplicationSubmissionService.PreparedApplication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Public worker registration: account, worker profile and first application in one step. */
@Service
public class WorkerRegistrationService {

  private final UserService userService;
  private final WorkerProfileRepository profileRepository;
  private final ApplicationSubmissionService submissionService;
  private final EmailVerificationService emailVerificationService;

  public WorkerRegistrationService(
      UserService userService,
      WorkerProfileRepository profileRepository,
      ApplicationSubmissionService submissionService,
      EmailVerificationService emailVerificationService) {
    this.userService = userService;
    this.profileRepository = profileRepository;
    this.submissionService = submissionService;
    this.emailVerificationService = emailVerificationService;
  }

  /**
   * Requires a verified email (token from the email verification code). All-or-nothing: everything
   * is validated before any write, and the account, profile, application and stored files are
   * created in one transaction. If anything fails, nothing is kept (stored files are deleted on
   * rollback by the storage service).
   */
  @Transactional
  public UserResponse register(WorkerRegistrationRequest request, ApplicationFiles files) {
    PreparedApplication prepared = submissionService.prepare(request.toData(), files, null);
    User user =
        userService.createUser(
            request.fullName(),
            request.email(),
            request.phoneNumber(),
            request.password(),
            Role.WORKER);
    emailVerificationService.consumeToken(request.email(), request.emailVerificationToken());
    WorkerProfile profile = profileRepository.save(WorkerProfile.createUnverified(user));
    submissionService.submit(profile, user, prepared);
    return UserResponse.from(user, profile.getVerificationStatus());
  }
}
