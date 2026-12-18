package com.homerepair.finance.support;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import com.homerepair.worker.repository.WorkerProfileRepository;
import org.springframework.stereotype.Component;

/**
 * Resolves the signed-in user for financial endpoints and re-checks role, account status and the
 * session inside the transaction. Workers whose approval was revoked keep read access to their own
 * wallet (and can repay debt), so the wallet does not require a current approval.
 */
@Component
public class FinanceActors {

  /** A worker acting on their own wallet. */
  public record WorkerActor(User user, long profileId) {
    public long userId() {
      return user.getId();
    }
  }

  private final UserRepository users;
  private final WorkerProfileRepository profiles;

  public FinanceActors(UserRepository users, WorkerProfileRepository profiles) {
    this.users = users;
    this.profiles = profiles;
  }

  public User customer(AuthenticatedUser principal) {
    return require(principal, Role.CUSTOMER);
  }

  public WorkerActor worker(AuthenticatedUser principal) {
    User user = require(principal, Role.WORKER);
    var profile =
        profiles
            .findByUserId(user.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    return new WorkerActor(user, profile.getId());
  }

  public User admin(AuthenticatedUser principal) {
    return require(principal, Role.ADMIN);
  }

  private User require(AuthenticatedUser principal, Role role) {
    if (principal == null) throw new ApiException(ErrorCode.UNAUTHORIZED);
    User user =
        users.findById(principal.id()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    if (user.getRole() != role || user.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.FORBIDDEN);
    }
    if (user.getSessionVersion() != principal.sessionVersion()) {
      throw new ApiException(ErrorCode.INVALID_TOKEN);
    }
    return user;
  }
}
