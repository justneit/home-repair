package com.homerepair.realtime;

import com.homerepair.security.AuthenticatedUser;
import java.security.Principal;

public record RealtimePrincipal(AuthenticatedUser user) implements Principal {
  @Override
  public String getName() {
    return user.id().toString();
  }
}
