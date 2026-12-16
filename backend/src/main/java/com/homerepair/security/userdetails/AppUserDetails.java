package com.homerepair.security.userdetails;

import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Adapter used only during email/password login. */
public record AppUserDetails(User user) implements UserDetails {

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority(user.getRole().authority()));
  }

  @Override
  public String getPassword() {
    return user.getPasswordHash();
  }

  @Override
  public String getUsername() {
    return user.getEmail();
  }

  @Override
  public boolean isAccountNonLocked() {
    return user.getStatus() != AccountStatus.SUSPENDED;
  }

  @Override
  public boolean isEnabled() {
    return user.getStatus() != AccountStatus.INACTIVE;
  }
}
