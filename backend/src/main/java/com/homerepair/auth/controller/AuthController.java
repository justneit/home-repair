package com.homerepair.auth.controller;

import com.homerepair.auth.dto.AuthResponse;
import com.homerepair.auth.dto.GoogleLoginRequest;
import com.homerepair.auth.dto.GoogleLoginResponse;
import com.homerepair.auth.dto.GoogleRegisterRequest;
import com.homerepair.auth.dto.LoginRequest;
import com.homerepair.auth.dto.RegisterRequest;
import com.homerepair.auth.dto.SendVerificationCodeRequest;
import com.homerepair.auth.dto.UserResponse;
import com.homerepair.auth.dto.VerifyEmailCodeRequest;
import com.homerepair.auth.google.GoogleAuthService;
import com.homerepair.auth.google.GoogleAuthService.GoogleLoginResult;
import com.homerepair.auth.service.AuthService;
import com.homerepair.auth.service.AuthService.SessionTokens;
import com.homerepair.auth.service.EmailVerificationService;
import com.homerepair.auth.service.EmailVerificationService.CodeSent;
import com.homerepair.auth.service.EmailVerificationService.EmailVerified;
import com.homerepair.auth.service.RefreshTokenCookieService;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.response.ErrorResponse;
import com.homerepair.config.OpenApiConfig;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(
    name = "Authentication",
    description =
        "Registration, login and session management. Login and refresh set the HttpOnly cookie"
            + " hr_refresh_token (Path=/api/v1/auth); refresh and logout read it. All POST"
            + " requests must come from a trusted Origin (the frontend or this API's own origin).")
public class AuthController {

  private final AuthService authService;
  private final RefreshTokenCookieService cookieService;
  private final EmailVerificationService emailVerificationService;
  private final GoogleAuthService googleAuthService;

  public AuthController(
      AuthService authService,
      RefreshTokenCookieService cookieService,
      EmailVerificationService emailVerificationService,
      GoogleAuthService googleAuthService) {
    this.authService = authService;
    this.cookieService = cookieService;
    this.emailVerificationService = emailVerificationService;
    this.googleAuthService = googleAuthService;
  }

  @PostMapping("/email-verification/send")
  @Operation(
      summary = "Email a 6-digit verification code (step 1 of registration)",
      description =
          "Valid 10 minutes, 5 attempts. At most one code per 60 s and 5 per hour per email.")
  @ApiResponse(responseCode = "200", description = "Code sent")
  @ApiResponse(
      responseCode = "409",
      description = "EMAIL_ALREADY_EXISTS or PHONE_NUMBER_ALREADY_EXISTS",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "429",
      description = "VERIFICATION_CODE_RATE_LIMITED",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "503",
      description = "EMAIL_DELIVERY_FAILED",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public CodeSent sendVerificationCode(@Valid @RequestBody SendVerificationCodeRequest request) {
    return emailVerificationService.sendCode(request.email(), request.phoneNumber());
  }

  @PostMapping("/email-verification/verify")
  @Operation(
      summary = "Check the code and get a verification token (step 2 of registration)",
      description =
          "The single-use token (valid 60 minutes) must be sent as emailVerificationToken when"
              + " registering a customer or worker with the same email.")
  @ApiResponse(responseCode = "200", description = "Email verified")
  @ApiResponse(
      responseCode = "400",
      description =
          "VERIFICATION_CODE_INVALID, VERIFICATION_CODE_EXPIRED or"
              + " VERIFICATION_CODE_ATTEMPTS_EXCEEDED",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public EmailVerified verifyEmailCode(@Valid @RequestBody VerifyEmailCodeRequest request) {
    return emailVerificationService.verifyCode(request.email(), request.code());
  }

  @PostMapping("/google")
  @Operation(
      summary = "Sign in with Google (customers)",
      description =
          "Send the ID token from Google Identity Services. SIGNED_IN sets the refresh cookie like"
              + " /login. REGISTRATION_REQUIRED means no account exists yet: call"
              + " /google/register with a phone number.")
  @ApiResponse(responseCode = "200", description = "SIGNED_IN or REGISTRATION_REQUIRED")
  @ApiResponse(
      responseCode = "401",
      description = "GOOGLE_TOKEN_INVALID",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "403",
      description = "GOOGLE_ACCOUNT_NOT_ALLOWED, ACCOUNT_INACTIVE or ACCOUNT_SUSPENDED",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "503",
      description = "GOOGLE_LOGIN_UNAVAILABLE (GOOGLE_CLIENT_ID not configured)",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public ResponseEntity<GoogleLoginResponse> googleLogin(
      @Valid @RequestBody GoogleLoginRequest request) {
    GoogleLoginResult result = googleAuthService.login(request.idToken());
    if (result.session() == null) {
      return ResponseEntity.ok(result.body());
    }
    return ResponseEntity.ok()
        .header(
            HttpHeaders.SET_COOKIE,
            cookieService
                .create(result.session().refreshToken(), result.session().refreshExpiresAt())
                .toString())
        .body(result.body());
  }

  @PostMapping("/google/register")
  @Operation(
      summary = "Create a customer account from a Google sign-in",
      description = "Google has verified the email, so no email code is needed. Signs in.")
  @ApiResponse(responseCode = "200", description = "Account created and signed in")
  @ApiResponse(
      responseCode = "409",
      description = "EMAIL_ALREADY_EXISTS or PHONE_NUMBER_ALREADY_EXISTS",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public ResponseEntity<AuthResponse> googleRegister(
      @Valid @RequestBody GoogleRegisterRequest request) {
    return withRefreshCookie(googleAuthService.register(request));
  }

  @PostMapping("/register")
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Register a CUSTOMER account",
      description =
          "Requires emailVerificationToken from /email-verification/verify. Workers use"
              + " /register/worker.")
  @ApiResponse(responseCode = "201", description = "Account created")
  @ApiResponse(
      responseCode = "400",
      description = "VALIDATION_ERROR (also for WORKER/ADMIN roles) or EMAIL_NOT_VERIFIED",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "409",
      description = "EMAIL_ALREADY_EXISTS or PHONE_NUMBER_ALREADY_EXISTS",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public UserResponse register(@Valid @RequestBody RegisterRequest request) {
    return authService.register(request);
  }

  @PostMapping("/login")
  @Operation(
      summary = "Log in with email and password",
      description = "Returns an access token and sets the refresh cookie (new session).")
  @ApiResponse(responseCode = "200", description = "Authenticated; Set-Cookie: hr_refresh_token")
  @ApiResponse(
      responseCode = "401",
      description = "INVALID_CREDENTIALS",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "403",
      description = "ACCOUNT_INACTIVE, ACCOUNT_SUSPENDED or INVALID_ORIGIN",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
    SessionTokens tokens = authService.login(request);
    return withRefreshCookie(tokens);
  }

  @PostMapping("/refresh")
  @Operation(
      summary = "Renew the access token using the refresh cookie",
      description =
          "No access token needed. Rotates the refresh token (old one is revoked, new cookie is"
              + " set) without extending the session expiry. Reusing a rotated token revokes the"
              + " whole session.")
  @ApiResponse(responseCode = "200", description = "New access token; new refresh cookie")
  @ApiResponse(
      responseCode = "401",
      description =
          "REFRESH_TOKEN_INVALID, REFRESH_TOKEN_EXPIRED or REFRESH_TOKEN_REVOKED; cookie cleared",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public ResponseEntity<?> refresh(HttpServletRequest request) {
    try {
      return withRefreshCookie(authService.refresh(cookieService.readToken(request)));
    } catch (ApiException ex) {
      return ResponseEntity.status(ex.getErrorCode().getStatus())
          .header(HttpHeaders.SET_COOKIE, cookieService.clear().toString())
          .body(ErrorResponse.of(ex));
    }
  }

  @PostMapping("/logout")
  @Operation(
      summary = "Log out the current session",
      description =
          "Revokes the session identified by the refresh cookie and clears the cookie. Idempotent;"
              + " works with an expired access token. Already issued access tokens stay valid"
              + " until they expire (max. 15 minutes by default).")
  @ApiResponse(responseCode = "204", description = "Logged out; cookie cleared")
  public ResponseEntity<Void> logout(HttpServletRequest request) {
    authService.logout(cookieService.readToken(request));
    return ResponseEntity.noContent()
        .header(HttpHeaders.SET_COOKIE, cookieService.clear().toString())
        .build();
  }

  @GetMapping("/me")
  @PreAuthorize("isAuthenticated()")
  @SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
  @Operation(summary = "Current authenticated user")
  @ApiResponse(responseCode = "200", description = "Current user")
  @ApiResponse(
      responseCode = "401",
      description = "UNAUTHORIZED, TOKEN_EXPIRED or INVALID_TOKEN",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public UserResponse me(@AuthenticationPrincipal AuthenticatedUser principal) {
    return authService.currentUser(principal);
  }

  private ResponseEntity<AuthResponse> withRefreshCookie(SessionTokens tokens) {
    return ResponseEntity.ok()
        .header(
            HttpHeaders.SET_COOKIE,
            cookieService.create(tokens.refreshToken(), tokens.refreshExpiresAt()).toString())
        .body(tokens.body());
  }
}
