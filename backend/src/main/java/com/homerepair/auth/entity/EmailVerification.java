package com.homerepair.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A one-time code sent to an email address before registration. A correct code turns into a
 * single-use verification token that the registration request must present.
 */
@Entity
@Table(name = "email_verifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmailVerification {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "email", nullable = false, updatable = false)
  private String email;

  @Column(name = "code_hash", nullable = false, length = 64, updatable = false)
  private String codeHash;

  @Column(name = "expires_at", nullable = false, updatable = false)
  private Instant expiresAt;

  @Column(name = "failed_attempts", nullable = false)
  private int failedAttempts;

  @Column(name = "verified_at")
  private Instant verifiedAt;

  @Column(name = "token_hash", length = 64)
  private String tokenHash;

  @Column(name = "token_expires_at")
  private Instant tokenExpiresAt;

  @Column(name = "consumed_at")
  private Instant consumedAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  public static EmailVerification create(
      String email, String codeHash, Instant expiresAt, Instant now) {
    EmailVerification verification = new EmailVerification();
    verification.email = email;
    verification.codeHash = codeHash;
    verification.expiresAt = expiresAt;
    verification.createdAt = now;
    return verification;
  }

  public boolean isVerified() {
    return verifiedAt != null;
  }

  public void recordFailedAttempt() {
    failedAttempts++;
  }

  public void markVerified(String tokenHash, Instant tokenExpiresAt, Instant now) {
    this.verifiedAt = now;
    this.tokenHash = tokenHash;
    this.tokenExpiresAt = tokenExpiresAt;
  }

  public boolean isTokenUsableAt(Instant now) {
    return consumedAt == null && tokenExpiresAt != null && tokenExpiresAt.isAfter(now);
  }

  public void consume(Instant now) {
    consumedAt = now;
  }
}
