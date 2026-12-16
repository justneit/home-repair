package com.homerepair.worker.service;

import com.homerepair.user.entity.User;
import com.homerepair.user.enums.Role;
import com.homerepair.worker.enums.VerificationStatus;
import com.homerepair.worker.repository.WorkerProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads a worker's verification status from the database. The status is deliberately not a JWT
 * claim, so approvals and revocations take effect on the next request.
 */
@Service
public class WorkerVerificationStatusService {

  private final WorkerProfileRepository profileRepository;

  public WorkerVerificationStatusService(WorkerProfileRepository profileRepository) {
    this.profileRepository = profileRepository;
  }

  /** The status of a WORKER (UNVERIFIED if no profile exists), or {@code null} for other roles. */
  @Transactional(readOnly = true)
  public VerificationStatus statusOf(User user) {
    if (user.getRole() != Role.WORKER) {
      return null;
    }
    return profileRepository.findStatusByUserId(user.getId()).orElse(VerificationStatus.UNVERIFIED);
  }

  @Transactional(readOnly = true)
  public boolean isApproved(Long userId) {
    return profileRepository
        .findStatusByUserId(userId)
        .map(status -> status == VerificationStatus.APPROVED)
        .orElse(false);
  }
}
