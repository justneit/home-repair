package com.homerepair.auth.entity;

import com.homerepair.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Hash of one opaque refresh token. Tokens of the same login session share a family id. */
@Entity
@Table(name = "refresh_tokens")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RefreshToken {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(name = "token_hash", nullable = false)
  private String tokenHash;

  @Column(name = "token_family_id", nullable = false, length = 36)
  private String tokenFamilyId;

  @Column(name = "session_version", nullable = false)
  private long sessionVersion;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "revoked_at")
  private Instant revokedAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  public static RefreshToken create(
      User user, String tokenHash, String tokenFamilyId, Instant expiresAt, Instant createdAt) {
    RefreshToken token = new RefreshToken();
    token.user = user;
    token.sessionVersion = user.getSessionVersion();
    token.tokenHash = tokenHash;
    token.tokenFamilyId = tokenFamilyId;
    token.expiresAt = expiresAt;
    token.createdAt = createdAt;
    return token;
  }

  public boolean isRevoked() {
    return revokedAt != null;
  }

  public boolean isExpiredAt(Instant now) {
    return !expiresAt.isAfter(now);
  }

  public void revoke(Instant now) {
    if (revokedAt == null) {
      revokedAt = now;
    }
  }
}
