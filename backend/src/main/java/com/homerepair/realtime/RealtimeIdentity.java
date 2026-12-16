package com.homerepair.realtime;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.repository.UserRepository;
import org.springframework.stereotype.Component;

@Component
public class RealtimeIdentity {
  private final UserRepository users;

  public RealtimeIdentity(UserRepository users) {
    this.users = users;
  }

  public void verify(AuthenticatedUser principal) {
    if (principal == null) {
      throw new ApiException(ErrorCode.UNAUTHORIZED);
    }
    var user =
        users.findById(principal.id()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    if (user.getRole() != principal.role()
        || user.getSessionVersion() != principal.sessionVersion()
        || user.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.INVALID_TOKEN);
    }
  }
}
