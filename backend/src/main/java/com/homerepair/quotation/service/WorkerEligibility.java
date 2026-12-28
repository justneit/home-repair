package com.homerepair.quotation.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicecategory.entity.ServiceCategory;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import com.homerepair.worker.entity.WorkerProfile;
import com.homerepair.worker.entity.WorkerServiceArea;
import com.homerepair.worker.enums.VerificationStatus;
import com.homerepair.worker.enums.WorkerAvailability;
import com.homerepair.worker.repository.WorkerProfileRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Rule-based matching between workers and requests. A worker may discover and quote a request when
 * the account is active, the verification is effectively approved, the worker is available, the
 * request's (active) category belongs to the approved application, and one of the worker's
 * structured service areas covers the request's ward (or its whole province).
 */
@Component
public class WorkerEligibility {

  /** Why a worker cannot currently take a request. */
  public enum Issue {
    ACCOUNT_INACTIVE,
    NOT_APPROVED,
    UNAVAILABLE,
    NO_CATEGORIES,
    NO_SERVICE_AREAS,
    NOT_MATCHING,
    /** The request is no longer open for quotations. */
    REQUEST_CLOSED,
    /** The worker already has another appointment overlapping the proposed one. */
    EXPIRED,
    SCHEDULE_CONFLICT,
    /**
     * Debt over the limit, overdue debt, a frozen wallet or not enough capacity for the platform
     * commission of this quotation.
     */
    FINANCIAL_RESTRICTION
  }

  /** A worker with what matching needs, loaded inside the caller's transaction. */
  public record Worker(
      User user,
      WorkerProfile profile,
      List<ServiceCategory> categories,
      Set<WorkerServiceArea> areas) {

    public Long profileId() {
      return profile.getId();
    }

    public boolean active() {
      return user.getStatus() == AccountStatus.ACTIVE;
    }

    public boolean approved() {
      return profile.getVerificationStatus() == VerificationStatus.APPROVED
          && profile.getApprovedApplication() != null;
    }

    public boolean available() {
      return profile.getAvailability() == WorkerAvailability.AVAILABLE;
    }

    /** Ids of approved categories that are still active (used for discovery). */
    public Set<Long> activeCategoryIds() {
      return categories.stream()
          .filter(ServiceCategory::isActive)
          .map(ServiceCategory::getId)
          .collect(Collectors.toSet());
    }

    public boolean covers(ServiceRequest request) {
      var address = request.getAddress();
      return areas.stream()
          .anyMatch(area ->
              area.provinceCode().equals(address.getProvinceCode())
                  && (area.wardCode().isEmpty() || area.wardCode().equals(address.getWardCode())));
    }

    /**
     * Category and area match. {@code requireActiveCategory} is false when re-checking a quotation
     * the customer accepts: a category deactivated afterwards does not invalidate it.
     */
    public boolean matches(ServiceRequest request, boolean requireActiveCategory) {
      Long categoryId = request.getCategory().getId();
      boolean category =
          requireActiveCategory
              ? activeCategoryIds().contains(categoryId)
              : categories.stream().anyMatch(candidate -> candidate.getId().equals(categoryId));
      return approved() && category && covers(request);
    }

    /** Problems that keep the worker from receiving any new job. */
    public List<Issue> generalIssues() {
      List<Issue> issues = new ArrayList<>();
      if (!active()) issues.add(Issue.ACCOUNT_INACTIVE);
      if (!approved()) issues.add(Issue.NOT_APPROVED);
      if (!available()) issues.add(Issue.UNAVAILABLE);
      if (activeCategoryIds().isEmpty()) issues.add(Issue.NO_CATEGORIES);
      if (areas.isEmpty()) issues.add(Issue.NO_SERVICE_AREAS);
      return issues;
    }

    /** Why the worker cannot take this request now, or {@code null} if they can. */
    public Issue issueFor(ServiceRequest request, boolean requireActiveCategory) {
      if (!active()) return Issue.ACCOUNT_INACTIVE;
      if (!approved()) return Issue.NOT_APPROVED;
      if (!matches(request, requireActiveCategory)) return Issue.NOT_MATCHING;
      if (!available()) return Issue.UNAVAILABLE;
      return null;
    }
  }

  private final UserRepository users;
  private final WorkerProfileRepository profiles;

  public WorkerEligibility(UserRepository users, WorkerProfileRepository profiles) {
    this.users = users;
    this.profiles = profiles;
  }

  /**
   * The signed-in worker. Requires an active account, a current session and an effective approval
   * (the security filter checks the status too; this re-checks inside the transaction).
   */
  public Worker signedIn(AuthenticatedUser principal) {
    User user =
        users.findById(principal.id()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    if (user.getRole() != Role.WORKER || user.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.FORBIDDEN);
    }
    if (user.getSessionVersion() != principal.sessionVersion()) {
      throw new ApiException(ErrorCode.INVALID_TOKEN);
    }
    Worker worker =
        of(
            profiles
                .findByUserId(user.getId())
                .orElseThrow(() -> new ApiException(ErrorCode.WORKER_VERIFICATION_REQUIRED)));
    if (!worker.approved()) {
      throw new ApiException(ErrorCode.WORKER_VERIFICATION_REQUIRED);
    }
    return worker;
  }

  public Worker of(WorkerProfile profile) {
    var approved = profile.getApprovedApplication();
    List<ServiceCategory> categories =
        approved == null ? List.of() : List.copyOf(approved.getCategories());
    return new Worker(
        profile.getUser(), profile, categories, Set.copyOf(profile.getServiceAreas()));
  }
}
