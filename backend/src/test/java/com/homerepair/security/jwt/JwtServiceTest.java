package com.homerepair.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.user.enums.Role;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

  private static final String SECRET = randomSecret();
  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  private final JwtProperties properties =
      new JwtProperties(SECRET, "home-repair-api", "home-repair-web", 900);
  private final JwtService jwtService = new JwtService(properties, clockAt(NOW));

  @Test
  void issuesTokenWithOnlyTheExpectedClaims() {
    IssuedAccessToken issued = jwtService.issueAccessToken(42L, Role.WORKER);

    assertThat(issued.expiresInSeconds()).isEqualTo(900);
    Claims claims =
        Jwts.parser()
            .verifyWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET)))
            .clock(() -> java.util.Date.from(NOW))
            .build()
            .parseSignedClaims(issued.token())
            .getPayload();
    assertThat(claims.getSubject()).isEqualTo("42");
    assertThat(claims.get("role", String.class)).isEqualTo("WORKER");
    assertThat(claims.getIssuer()).isEqualTo("home-repair-api");
    assertThat(claims.getAudience()).containsExactly("home-repair-web");
    assertThat(claims.getId()).isNotBlank();
    assertThat(claims.getIssuedAt().toInstant()).isEqualTo(NOW);
    assertThat(claims.getExpiration().toInstant()).isEqualTo(NOW.plusSeconds(900));
    assertThat(claims.keySet())
        .containsExactlyInAnyOrder("jti", "sub", "role", "iss", "aud", "iat", "exp");
  }

  @Test
  void parsesValidToken() {
    String token = jwtService.issueAccessToken(7L, Role.CUSTOMER).token();

    assertThat(jwtService.parseAccessToken(token))
        .isEqualTo(new AuthenticatedUser(7L, Role.CUSTOMER));
  }

  @Test
  void rejectsExpiredToken() {
    String token = jwtService.issueAccessToken(7L, Role.CUSTOMER).token();
    JwtService later = new JwtService(properties, clockAt(NOW.plusSeconds(901)));

    assertRejected(() -> later.parseAccessToken(token), ErrorCode.TOKEN_EXPIRED);
  }

  @Test
  void rejectsTokenSignedWithAnotherKey() {
    JwtService other =
        new JwtService(
            new JwtProperties(randomSecret(), "home-repair-api", "home-repair-web", 900),
            clockAt(NOW));
    String token = other.issueAccessToken(7L, Role.ADMIN).token();

    assertRejected(() -> jwtService.parseAccessToken(token), ErrorCode.INVALID_TOKEN);
  }

  @Test
  void rejectsTamperedPayload() {
    String[] parts = jwtService.issueAccessToken(7L, Role.CUSTOMER).token().split("\\.");
    String forgedPayload =
        Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(
                new String(Base64.getUrlDecoder().decode(parts[1]))
                    .replace("CUSTOMER", "ADMIN")
                    .getBytes());
    String forged = parts[0] + "." + forgedPayload + "." + parts[2];

    assertRejected(() -> jwtService.parseAccessToken(forged), ErrorCode.INVALID_TOKEN);
  }

  @Test
  void rejectsWrongIssuerAndAudience() {
    String wrongIssuer =
        new JwtService(
                new JwtProperties(SECRET, "someone-else", "home-repair-web", 900), clockAt(NOW))
            .issueAccessToken(1L, Role.CUSTOMER)
            .token();
    String wrongAudience =
        new JwtService(
                new JwtProperties(SECRET, "home-repair-api", "another-app", 900), clockAt(NOW))
            .issueAccessToken(1L, Role.CUSTOMER)
            .token();

    assertRejected(() -> jwtService.parseAccessToken(wrongIssuer), ErrorCode.INVALID_TOKEN);
    assertRejected(() -> jwtService.parseAccessToken(wrongAudience), ErrorCode.INVALID_TOKEN);
  }

  @Test
  void rejectsMalformedAndUnsignedTokens() {
    String unsigned =
        Jwts.builder()
            .subject("1")
            .claim("role", "ADMIN")
            .issuer("home-repair-api")
            .audience()
            .add("home-repair-web")
            .and()
            .compact();

    assertRejected(() -> jwtService.parseAccessToken("not-a-jwt"), ErrorCode.INVALID_TOKEN);
    assertRejected(() -> jwtService.parseAccessToken(""), ErrorCode.INVALID_TOKEN);
    assertRejected(() -> jwtService.parseAccessToken(unsigned), ErrorCode.INVALID_TOKEN);
  }

  @Test
  void failsFastWhenSecretIsMissingOrWeak() {
    assertThatThrownBy(() -> JwtService.buildKey(""))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("JWT_SECRET is not configured");
    assertThatThrownBy(() -> JwtService.buildKey(Base64.getEncoder().encodeToString(new byte[16])))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("256 bits");
    assertThatThrownBy(() -> JwtService.buildKey("not base64 !!"))
        .isInstanceOf(IllegalStateException.class);
  }

  private static void assertRejected(Runnable call, ErrorCode expected) {
    assertThatThrownBy(call::run)
        .isInstanceOf(ApiException.class)
        .extracting(ex -> ((ApiException) ex).getErrorCode())
        .isEqualTo(expected);
  }

  private static Clock clockAt(Instant instant) {
    return Clock.fixed(instant, ZoneOffset.UTC);
  }

  private static String randomSecret() {
    byte[] bytes = new byte[48];
    new SecureRandom().nextBytes(bytes);
    return Base64.getEncoder().encodeToString(bytes);
  }
}
