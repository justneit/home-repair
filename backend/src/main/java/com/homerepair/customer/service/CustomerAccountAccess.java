package com.homerepair.customer.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import org.springframework.stereotype.Component;

/** Loads the signed-in customer, rejecting inactive accounts and outdated sessions. */
@Component
public class CustomerAccountAccess {
  private final UserRepository users;

  CustomerAccountAccess(UserRepository users) {
    this.users = users;
  }

  public User read(AuthenticatedUser principal) {
    return check(
        users.findById(principal.id()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED)),
        principal);
  }

  // Serialize mutations for one customer, including creation of their very first address.
  public User lock(AuthenticatedUser principal) {
    return check(
        users
            .findByIdForUpdate(principal.id())
            .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED)),
        principal);
  }

  private User check(User user, AuthenticatedUser principal) {
    if (user.getRole() != Role.CUSTOMER || user.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.FORBIDDEN);
    }
    if (user.getSessionVersion() != principal.sessionVersion()) {
      throw new ApiException(ErrorCode.INVALID_TOKEN);
    }
    return user;
  }
}
