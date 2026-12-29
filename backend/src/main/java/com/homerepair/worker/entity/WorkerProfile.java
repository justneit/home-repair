package com.homerepair.worker.entity;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.worker.enums.VerificationStatus;
import com.homerepair.worker.enums.WorkerAvailability;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Worker-specific data of a WORKER account. Holds the verification status, which is separate from
 * the account status, and points to the most recent application.
 */
@Entity
@Table(name = "worker_profiles")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkerProfile {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @OneToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false, updatable = false)
  private User user;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "verification_status", nullable = false, length = 20)
  private VerificationStatus verificationStatus;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "current_application_id")
  private WorkerVerificationApplication currentApplication;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "approved_application_id")
  private WorkerVerificationApplication approvedApplication;

  @Column(name = "professional_introduction", length = 2000)
  private String professionalIntroduction;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(nullable = false, length = 20)
  private WorkerAvailability availability = WorkerAvailability.UNAVAILABLE;

  @ElementCollection
  @CollectionTable(
      name = "worker_service_areas",
      joinColumns = @JoinColumn(name = "worker_profile_id"))
  @org.hibernate.annotations.BatchSize(size = 50)
  private Set<WorkerServiceArea> serviceAreas = new HashSet<>();

  @Column(name = "approved_at")
  private Instant approvedAt;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public static WorkerProfile createUnverified(User user) {
    WorkerProfile profile = new WorkerProfile();
    profile.user = user;
    profile.verificationStatus = VerificationStatus.UNVERIFIED;
    return profile;
  }

  public boolean canSubmit() {
    return currentApplication == null
        || currentApplication.getStatus() != VerificationStatus.PENDING;
  }

  /** The current application is the latest submission, including revisions. */
  public void submitted(WorkerVerificationApplication application) {
    requireStatus(canSubmit());
    currentApplication = application;
    if (approvedApplication == null) {
      verificationStatus = VerificationStatus.PENDING;
    }
  }

  public void approved(Instant now) {
    approvedApplication = currentApplication;
    verificationStatus = VerificationStatus.APPROVED;
    approvedAt = now;
  }

  public void rejected() {
    if (verificationStatus == VerificationStatus.PENDING) {
      verificationStatus = VerificationStatus.REJECTED;
    }
  }

  public void revoked() {
    requireStatus(verificationStatus == VerificationStatus.APPROVED);
    verificationStatus = VerificationStatus.REVOKED;
    approvedAt = null;
    approvedApplication = null;
    availability = WorkerAvailability.UNAVAILABLE;
  }

  public void updateIntroduction(String introduction) {
    professionalIntroduction = introduction;
  }

  public void replaceServiceAreas(Set<WorkerServiceArea> areas) {
    serviceAreas.retainAll(areas);
    serviceAreas.addAll(areas);
  }

  public void updateAvailability(WorkerAvailability availability) {
    if (availability == WorkerAvailability.AVAILABLE
        && (verificationStatus != VerificationStatus.APPROVED
            || user.getStatus() != AccountStatus.ACTIVE)) {
      throw new ApiException(ErrorCode.WORKER_VERIFICATION_REQUIRED);
    }
    this.availability = availability;
  }

  private static void requireStatus(boolean allowed) {
    if (!allowed) {
      throw new ApiException(ErrorCode.VERIFICATION_STATUS_CONFLICT);
    }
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
