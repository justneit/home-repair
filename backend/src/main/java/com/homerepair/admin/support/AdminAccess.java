package com.homerepair.admin.support;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import org.springframework.stereotype.Component;

/**
 * Re-checks the signed-in administrator for management endpoints. {@code /api/v1/admin/**} already
 * requires the ADMIN role in the security configuration; this additionally rejects administrator
 * accounts that are no longer active and tokens of an older session.
 */
@Component
public class AdminAccess {

  private final UserRepository users;

  public AdminAccess(UserRepository users) {
    this.users = users;
  }

  public User require(AuthenticatedUser principal) {
    if (principal == null) throw new ApiException(ErrorCode.UNAUTHORIZED);
    User user =
        users.findById(principal.id()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    if (user.getRole() != Role.ADMIN || user.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.FORBIDDEN);
    }
    if (user.getSessionVersion() != principal.sessionVersion()) {
      throw new ApiException(ErrorCode.INVALID_TOKEN);
    }
    return user;
  }
}
