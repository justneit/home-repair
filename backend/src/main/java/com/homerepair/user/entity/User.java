package com.homerepair.user.entity;

import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@DynamicUpdate
@Table(name = "users")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "full_name", nullable = false, length = 100)
  private String fullName;

  @Column(name = "email", nullable = false)
  private String email;

  @Column(name = "phone_number", nullable = false, length = 20)
  private String phoneNumber;

  @Column(name = "avatar_storage_key", length = 128)
  private String avatarStorageKey;

  @Column(name = "session_version", nullable = false)
  private long sessionVersion;

  /** Null for accounts created through Google sign-in; password login then always fails. */
  @Column(name = "password_hash")
  private String passwordHash;

  /** Google account id ("sub" claim) once the account has signed in with Google. */
  @Column(name = "google_subject")
  private String googleSubject;

  // VARCHAR column (not a native MySQL ENUM), matching the Flyway migration.
  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "role", nullable = false, length = 20)
  private Role role;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 20)
  private AccountStatus status;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  /**
   * Creates a new ACTIVE account. All values must already be normalized and the password hashed.
   */
  public static User create(
      String fullName, String email, String phoneNumber, String passwordHash, Role role) {
    User user = new User();
    user.fullName = fullName;
    user.email = email;
    user.phoneNumber = phoneNumber;
    user.passwordHash = passwordHash;
    user.role = role;
    user.status = AccountStatus.ACTIVE;
    return user;
  }

  /** A CUSTOMER account created through Google sign-in (no password). Values must be normalized. */
  public static User createFromGoogle(
      String fullName, String email, String phoneNumber, String googleSubject) {
    User user = create(fullName, email, phoneNumber, null, Role.CUSTOMER);
    user.googleSubject = googleSubject;
    return user;
  }

  public void linkGoogle(String googleSubject) {
    this.googleSubject = googleSubject;
  }

  /** The value must already be normalized. */
  public void changeFullName(String fullName) {
    this.fullName = fullName;
  }

  public void changePhoneNumber(String phoneNumber) {
    this.phoneNumber = phoneNumber;
  }

  public void changeAvatar(String storageKey) {
    this.avatarStorageKey = storageKey;
  }

  public void changePassword(String encodedPassword) {
    this.passwordHash = encodedPassword;
    this.sessionVersion++;
  }

  @PrePersist
  void onCreate() {
    Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
    createdAt = now;
    updatedAt = now;
  }

  @PreUpdate
  void onUpdate() {
    updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
  }
}
