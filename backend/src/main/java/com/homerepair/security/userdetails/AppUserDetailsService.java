package com.homerepair.security.userdetails;

import com.homerepair.user.service.UserService;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Loads users by (normalized) email for the login authentication provider. */
@Service
public class AppUserDetailsService implements UserDetailsService {

  private final UserService userService;

  public AppUserDetailsService(UserService userService) {
    this.userService = userService;
  }

  @Override
  public UserDetails loadUserByUsername(String email) {
    return userService
        .findByEmail(email)
        .map(AppUserDetails::new)
        .orElseThrow(() -> new UsernameNotFoundException("User not found"));
  }
}
