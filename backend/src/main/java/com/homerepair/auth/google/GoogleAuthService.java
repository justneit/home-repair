package com.homerepair.auth.google;

import com.homerepair.auth.dto.GoogleLoginResponse;
import com.homerepair.auth.dto.GoogleRegisterRequest;
import com.homerepair.auth.service.AuthService;
import com.homerepair.auth.service.AuthService.SessionTokens;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import com.homerepair.user.service.UserService;
import com.homerepair.user.validation.ContactNormalizer;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Sign in with Google" for CUSTOMER accounts.
 *
 * <ul>
 *   <li>Known Google account, or an existing customer with the same (Google-verified) email: signs
 *       in; the Google account is linked on first use.
 *   <li>Unknown email: the frontend must complete registration with a phone number, because every
 *       account needs one. Google has verified the email, so no email code is needed.
 *   <li>Workers and admins cannot use Google sign-in.
 * </ul>
 */
@Service
public class GoogleAuthService {

  private final GoogleTokenVerifier verifier;
  private final UserService userService;
  private final UserRepository userRepository;
  private final AuthService authService;

  public GoogleAuthService(
      GoogleTokenVerifier verifier,
      UserService userService,
      UserRepository userRepository,
      AuthService authService) {
    this.verifier = verifier;
    this.userService = userService;
    this.userRepository = userRepository;
    this.authService = authService;
  }

  /** The login result plus the session tokens when signed in. */
  public record GoogleLoginResult(GoogleLoginResponse body, SessionTokens session) {}

  @Transactional
  public GoogleLoginResult login(String idToken) {
    GoogleIdentity identity = verifiedIdentity(idToken);
    Optional<User> existing =
        userService
            .findByGoogleSubject(identity.subject())
            .or(() -> userService.findByEmail(identity.email()));
    if (existing.isEmpty()) {
      return new GoogleLoginResult(
          GoogleLoginResponse.registrationRequired(
              ContactNormalizer.normalizeEmail(identity.email()), identity.name()),
          null);
    }
    User user = userRepository.findById(existing.get().getId()).orElseThrow();
    requireActiveCustomer(user);
    if (user.getGoogleSubject() == null) {
      user.linkGoogle(identity.subject());
    } else if (!user.getGoogleSubject().equals(identity.subject())) {
      // The email now belongs to a different Google account than the one linked.
      throw new ApiException(ErrorCode.GOOGLE_ACCOUNT_NOT_ALLOWED);
    }
    SessionTokens session = authService.startSession(user);
    return new GoogleLoginResult(GoogleLoginResponse.signedIn(session.body()), session);
  }

  @Transactional
  public SessionTokens register(GoogleRegisterRequest request) {
    GoogleIdentity identity = verifiedIdentity(request.idToken());
    if (userService.findByGoogleSubject(identity.subject()).isPresent()) {
      throw new ApiException(
          ErrorCode.EMAIL_ALREADY_EXISTS, Map.of("email", "Email address is already registered"));
    }
    User user =
        userService.createGoogleCustomer(
            request.fullName(), identity.email(), request.phoneNumber(), identity.subject());
    return authService.startSession(user);
  }

  private GoogleIdentity verifiedIdentity(String idToken) {
    GoogleIdentity identity = verifier.verify(idToken);
    if (!identity.emailVerified()) {
      throw new ApiException(ErrorCode.GOOGLE_TOKEN_INVALID);
    }
    return identity;
  }

  private static void requireActiveCustomer(User user) {
    if (user.getRole() != Role.CUSTOMER) {
      throw new ApiException(ErrorCode.GOOGLE_ACCOUNT_NOT_ALLOWED);
    }
    if (user.getStatus() == AccountStatus.SUSPENDED) {
      throw new ApiException(ErrorCode.ACCOUNT_SUSPENDED);
    }
    if (user.getStatus() == AccountStatus.INACTIVE) {
      throw new ApiException(ErrorCode.ACCOUNT_INACTIVE);
    }
  }
}
