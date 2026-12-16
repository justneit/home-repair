package com.homerepair.auth.service;

import com.homerepair.auth.config.AuthProperties;
import com.homerepair.auth.entity.RefreshToken;
import com.homerepair.auth.repository.RefreshTokenRepository;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues, rotates and revokes opaque refresh tokens. Only SHA-256 hashes are persisted; the raw
 * token exists only in the HttpOnly cookie.
 */
@Service
public class RefreshTokenService {

  private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
  private static final int TOKEN_BYTES = 32;

  private final RefreshTokenRepository repository;
  private final AuthProperties properties;
  private final Clock clock;
  private final SecureRandom secureRandom = new SecureRandom();

  public RefreshTokenService(
      RefreshTokenRepository repository, AuthProperties properties, Clock clock) {
    if (properties.refreshTokenExpirationSeconds() <= 0) {
      throw new IllegalStateException("JWT_REFRESH_TOKEN_EXPIRATION_SECONDS must be positive");
    }
    this.repository = repository;
    this.properties = properties;
    this.clock = clock;
  }

  /** Raw token to put in the cookie, its owner and the (absolute) session expiry. */
  public record IssuedRefreshToken(String rawToken, User user, Instant expiresAt) {}

  /** Starts a new session (token family) for a freshly authenticated user. */
  @Transactional
  public IssuedRefreshToken issue(User user) {
    Instant now = now();
    Instant expiresAt = now.plusSeconds(properties.refreshTokenExpirationSeconds());
    return store(user, UUID.randomUUID().toString(), expiresAt, now);
  }

  /**
   * Exchanges a valid refresh token for a new one in the same family, revoking the old token. The
   * token row is locked for the whole transaction, so concurrent calls with the same token cannot
   * both succeed.
   *
   * <p>Reuse detection: presenting a token that was revoked more than the grace period ago means it
   * was stolen or replayed, so every token of its family is revoked (the session ends). The revoke
   * must survive the 401, hence {@code noRollbackFor}.
   */
  @Transactional(noRollbackFor = ApiException.class)
  public IssuedRefreshToken rotate(String rawToken) {
    Instant now = now();
    RefreshToken current =
        repository
            .findByTokenHashForUpdate(hash(rawToken))
            .orElseThrow(() -> new ApiException(ErrorCode.REFRESH_TOKEN_INVALID));

    if (current.isRevoked()) {
      boolean withinGrace =
          !current.getRevokedAt().plusSeconds(properties.refreshReuseGraceSeconds()).isBefore(now);
      if (!withinGrace) {
        int revoked = repository.revokeFamily(current.getTokenFamilyId(), now);
        log.warn(
            "Refresh token reuse detected for user {}; revoked {} token(s) of the session",
            current.getUser().getId(),
            revoked);
      }
      throw new ApiException(ErrorCode.REFRESH_TOKEN_REVOKED);
    }
    if (current.isExpiredAt(now)) {
      throw new ApiException(ErrorCode.REFRESH_TOKEN_EXPIRED);
    }

    User user = current.getUser();
    if (current.getSessionVersion() != user.getSessionVersion()) {
      throw new ApiException(ErrorCode.REFRESH_TOKEN_REVOKED);
    }
    if (user.getStatus() != AccountStatus.ACTIVE) {
      repository.revokeFamily(current.getTokenFamilyId(), now);
      throw new ApiException(ErrorCode.REFRESH_TOKEN_REVOKED);
    }

    current.revoke(now);
    // Rotation keeps the original session expiry: a session cannot be extended indefinitely.
    return store(user, current.getTokenFamilyId(), current.getExpiresAt(), now);
  }

  /** Ends the session the token belongs to. Unknown or already revoked tokens are ignored. */
  @Transactional
  public void revokeSession(String rawToken) {
    repository
        .findByTokenHashForUpdate(hash(rawToken))
        .ifPresent(token -> repository.revokeFamily(token.getTokenFamilyId(), now()));
  }

  private IssuedRefreshToken store(User user, String familyId, Instant expiresAt, Instant now) {
    String rawToken = generateToken();
    repository.save(RefreshToken.create(user, hash(rawToken), familyId, expiresAt, now));
    return new IssuedRefreshToken(rawToken, user, expiresAt);
  }

  private String generateToken() {
    byte[] bytes = new byte[TOKEN_BYTES];
    secureRandom.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  /** Tokens carry 256 bits of entropy, so a fast unsalted hash is sufficient. */
  static String hash(String rawToken) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException ex) {
      throw new IllegalStateException("SHA-256 not available", ex);
    }
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
