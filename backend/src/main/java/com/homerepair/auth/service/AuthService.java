package com.homerepair.auth.service;

import com.homerepair.auth.dto.AuthResponse;
import com.homerepair.auth.dto.LoginRequest;
import com.homerepair.auth.dto.RegisterRequest;
import com.homerepair.auth.dto.UserResponse;
import com.homerepair.auth.service.RefreshTokenService.IssuedRefreshToken;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.security.jwt.IssuedAccessToken;
import com.homerepair.security.jwt.JwtService;
import com.homerepair.security.userdetails.AppUserDetails;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import com.homerepair.user.validation.ValidPassword;
import com.homerepair.worker.service.WorkerVerificationStatusService;
import java.time.Instant;
import java.util.Map;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

  private final UserService userService;
  private final AuthenticationManager authenticationManager;
  private final JwtService jwtService;
  private final RefreshTokenService refreshTokenService;
  private final WorkerVerificationStatusService verificationStatusService;
  private final EmailVerificationService emailVerificationService;

  public AuthService(
      UserService userService,
      AuthenticationManager authenticationManager,
      JwtService jwtService,
      RefreshTokenService refreshTokenService,
      WorkerVerificationStatusService verificationStatusService,
      EmailVerificationService emailVerificationService) {
    this.userService = userService;
    this.authenticationManager = authenticationManager;
    this.jwtService = jwtService;
    this.refreshTokenService = refreshTokenService;
    this.verificationStatusService = verificationStatusService;
    this.emailVerificationService = emailVerificationService;
  }

  /** Response body plus the refresh token the controller puts into the cookie. */
  public record SessionTokens(AuthResponse body, String refreshToken, Instant refreshExpiresAt) {}

  /**
   * Customer registration. WORKER accounts are refused here: they must be created through worker
   * registration, which requires a verification application with identity documents.
   *
   * <p>The email must have been verified with a code. Duplicate checks run first, so a taken
   * email/phone is still reported as a conflict; the verification token is used up in the same
   * transaction and returned if the registration fails.
   */
  @Transactional
  public UserResponse register(RegisterRequest request) {
    Role role = Role.valueOf(request.role());
    if (role != Role.CUSTOMER) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of(
              "role", "Role must be CUSTOMER; workers register via /api/v1/auth/register/worker"));
    }
    User user =
        userService.createUser(
            request.fullName(), request.email(), request.phoneNumber(), request.password(), role);
    emailVerificationService.consumeToken(request.email(), request.emailVerificationToken());
    return UserResponse.from(user, null);
  }

  /**
   * Verifies credentials first and the account status afterwards, so that a wrong password never
   * reveals whether an account is inactive or suspended.
   */
  @Transactional
  public SessionTokens login(LoginRequest request) {
    if (!ValidPassword.Validator.fitsBcryptLimit(request.password())) {
      throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
    }
    Authentication authentication;
    try {
      authentication =
          authenticationManager.authenticate(
              UsernamePasswordAuthenticationToken.unauthenticated(
                  request.email(), request.password()));
    } catch (DisabledException ex) {
      throw new ApiException(ErrorCode.ACCOUNT_INACTIVE);
    } catch (LockedException ex) {
      throw new ApiException(ErrorCode.ACCOUNT_SUSPENDED);
    } catch (BadCredentialsException ex) {
      throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
    }
    User user = ((AppUserDetails) authentication.getPrincipal()).user();
    return issueSession(refreshTokenService.issue(user));
  }

  public SessionTokens refresh(String rawRefreshToken) {
    if (rawRefreshToken == null) {
      throw new ApiException(ErrorCode.REFRESH_TOKEN_INVALID);
    }
    return issueSession(refreshTokenService.rotate(rawRefreshToken));
  }

  public void logout(String rawRefreshToken) {
    if (rawRefreshToken != null) {
      refreshTokenService.revokeSession(rawRefreshToken);
    }
  }

  public UserResponse currentUser(AuthenticatedUser principal) {
    return userService
        .findById(principal.id())
        .map(this::toResponse)
        .orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
  }

  /** Starts a new session (refresh token family) for a user authenticated by other means. */
  @Transactional
  public SessionTokens startSession(User user) {
    return issueSession(refreshTokenService.issue(user));
  }

  private SessionTokens issueSession(IssuedRefreshToken refreshToken) {
    User user = refreshToken.user();
    IssuedAccessToken accessToken =
        jwtService.issueAccessToken(user.getId(), user.getRole(), user.getSessionVersion());
    AuthResponse body =
        new AuthResponse(
            accessToken.token(), "Bearer", accessToken.expiresInSeconds(), toResponse(user));
    return new SessionTokens(body, refreshToken.rawToken(), refreshToken.expiresAt());
  }

  private UserResponse toResponse(User user) {
    return UserResponse.from(user, verificationStatusService.statusOf(user));
  }
}
