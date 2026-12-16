package com.homerepair.security.jwt;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import io.jsonwebtoken.security.Keys;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/** Issues and validates short-lived HS256 access tokens. */
@Service
public class JwtService {

  static final String ROLE_CLAIM = "role";
  private static final int MIN_KEY_BYTES = 32;

  private final JwtProperties properties;
  private final Clock clock;
  private final SecretKey key;
  private final JwtParser parser;

  public JwtService(JwtProperties properties, Clock clock) {
    if (!StringUtils.hasText(properties.issuer()) || !StringUtils.hasText(properties.audience())) {
      throw new IllegalStateException("app.jwt.issuer and app.jwt.audience must be configured");
    }
    if (properties.accessTokenExpirationSeconds() <= 0) {
      throw new IllegalStateException("JWT_ACCESS_TOKEN_EXPIRATION_SECONDS must be positive");
    }
    this.properties = properties;
    this.clock = clock;
    this.key = buildKey(properties.secret());
    this.parser =
        Jwts.parser()
            .verifyWith(key)
            .requireIssuer(properties.issuer())
            .requireAudience(properties.audience())
            .clock(() -> Date.from(clock.instant()))
            .build();
  }

  /** Fails application startup when the signing key is missing or too weak. */
  static SecretKey buildKey(String secret) {
    if (!StringUtils.hasText(secret)) {
      throw new IllegalStateException(
          "JWT_SECRET is not configured. Set a Base64-encoded key of at least 256 bits, "
              + "e.g. generated with: openssl rand -base64 48");
    }
    byte[] bytes;
    try {
      bytes = Decoders.BASE64.decode(secret.trim());
    } catch (DecodingException ex) {
      throw new IllegalStateException("JWT_SECRET must be Base64-encoded");
    }
    if (bytes.length < MIN_KEY_BYTES) {
      throw new IllegalStateException("JWT_SECRET must decode to at least 256 bits (32 bytes)");
    }
    return Keys.hmacShaKeyFor(bytes);
  }

  public IssuedAccessToken issueAccessToken(Long userId, Role role) {
    return issueAccessToken(userId, role, 0);
  }

  public IssuedAccessToken issueAccessToken(Long userId, Role role, long sessionVersion) {
    Instant now = clock.instant();
    Instant expiresAt = now.plusSeconds(properties.accessTokenExpirationSeconds());
    var builder =
        Jwts.builder()
            .id(UUID.randomUUID().toString())
            .subject(String.valueOf(userId))
            .claim(ROLE_CLAIM, role.name())
            .issuer(properties.issuer())
            .audience()
            .add(properties.audience())
            .and()
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiresAt));
    if (sessionVersion != 0) {
      builder.claim("sv", sessionVersion);
    }
    String token = builder.signWith(key, Jwts.SIG.HS256).compact();
    return new IssuedAccessToken(token, properties.accessTokenExpirationSeconds());
  }

  /**
   * Validates signature, issuer, audience and expiration.
   *
   * @throws ApiException {@code TOKEN_EXPIRED} or {@code INVALID_TOKEN}
   */
  public AuthenticatedUser parseAccessToken(String token) {
    return parseAccessSession(token).user();
  }

  public record AccessSession(AuthenticatedUser user, Instant expiresAt) {}

  public AccessSession parseAccessSession(String token) {
    try {
      Claims claims = parser.parseSignedClaims(token).getPayload();
      if (claims.getId() == null || claims.getExpiration() == null) {
        throw new ApiException(ErrorCode.INVALID_TOKEN);
      }
      Long userId = Long.valueOf(claims.getSubject());
      Role role = Role.valueOf(claims.get(ROLE_CLAIM, String.class));
      Long version = claims.get("sv", Long.class);
      return new AccessSession(
          new AuthenticatedUser(userId, role, version == null ? 0 : version),
          claims.getExpiration().toInstant());
    } catch (ExpiredJwtException ex) {
      throw new ApiException(ErrorCode.TOKEN_EXPIRED);
    } catch (JwtException | IllegalArgumentException | NullPointerException ex) {
      throw new ApiException(ErrorCode.INVALID_TOKEN);
    }
  }
}
