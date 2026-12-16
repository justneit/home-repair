package com.homerepair.security;

import com.homerepair.user.enums.Role;

/** Principal built from a validated access token. Holds only what the token carries. */
public record AuthenticatedUser(Long id, Role role, long sessionVersion) {
  public AuthenticatedUser(Long id, Role role) {
    this(id, role, 0);
  }
}
