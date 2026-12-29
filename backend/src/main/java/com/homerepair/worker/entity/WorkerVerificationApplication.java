package com.homerepair.worker.entity;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.servicecategory.entity.ServiceCategory;
import com.homerepair.user.entity.User;
import com.homerepair.worker.enums.VerificationStatus;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One submitted verification application: a snapshot of the data and documents the worker
 * submitted, plus the review outcome. Never edited after submission except for its review fields; a
 * correction is a new application.
 */
@Entity
@Table(name = "worker_verification_applications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkerVerificationApplication {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "worker_profile_id", nullable = false, updatable = false)
  private WorkerProfile profile;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 20)
  private VerificationStatus status;

  @Column(name = "full_name", nullable = false, length = 100)
  private String fullName;

  @Column(name = "date_of_birth", nullable = false)
  private LocalDate dateOfBirth;

  @Column(name = "residential_address", nullable = false)
  private String residentialAddress;

  @Column(name = "years_of_experience", nullable = false)
  private int yearsOfExperience;

  @Column(name = "introduction", nullable = false, length = 2000)
  private String introduction;

  @ManyToMany(fetch = FetchType.LAZY)
  @JoinTable(
      name = "worker_application_categories",
      joinColumns = @JoinColumn(name = "application_id"),
      inverseJoinColumns = @JoinColumn(name = "category_id"))
  @org.hibernate.annotations.BatchSize(size = 50)
  private Set<ServiceCategory> categories = new HashSet<>();

  @ElementCollection(fetch = FetchType.LAZY)
  @CollectionTable(
      name = "worker_application_service_areas",
      joinColumns = @JoinColumn(name = "application_id"))
  @OrderColumn(name = "sort_order")
  @Column(name = "area", nullable = false, length = 100)
  private List<String> serviceAreas = new ArrayList<>();

  @OneToMany(mappedBy = "application", cascade = CascadeType.ALL)
  @OrderBy("id")
  private List<WorkerVerificationDocument> documents = new ArrayList<>();

  @Column(name = "consent_given_at", nullable = false, updatable = false)
  private Instant consentGivenAt;

  @Column(name = "submitted_at", nullable = false, updatable = false)
  private Instant submittedAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "reviewed_by")
  private User reviewedBy;

  @Column(name = "reviewed_at")
  private Instant reviewedAt;

  @Column(name = "rejection_reason", length = 1000)
  private String rejectionReason;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "revoked_by")
  private User revokedBy;

  @Column(name = "revoked_at")
  private Instant revokedAt;

  @Column(name = "revocation_reason", length = 1000)
  private String revocationReason;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public static WorkerVerificationApplication submit(
      WorkerProfile profile,
      String fullName,
      LocalDate dateOfBirth,
      String residentialAddress,
      int yearsOfExperience,
      String introduction,
      Set<ServiceCategory> categories,
      List<String> serviceAreas,
      Instant now) {
    WorkerVerificationApplication application = new WorkerVerificationApplication();
    application.profile = profile;
    application.status = VerificationStatus.PENDING;
    application.fullName = fullName;
    application.dateOfBirth = dateOfBirth;
    application.residentialAddress = residentialAddress;
    application.yearsOfExperience = yearsOfExperience;
    application.introduction = introduction;
    application.categories = new HashSet<>(categories);
    application.serviceAreas = new ArrayList<>(serviceAreas);
    application.consentGivenAt = now;
    application.submittedAt = now;
    return application;
  }

  public void addDocument(WorkerVerificationDocument document) {
    document.attachTo(this);
    documents.add(document);
  }

  public void approve(User admin, Instant now) {
    requireStatus(VerificationStatus.PENDING);
    status = VerificationStatus.APPROVED;
    reviewedBy = admin;
    reviewedAt = now;
  }

  public void reject(User admin, Instant now, String reason) {
    requireStatus(VerificationStatus.PENDING);
    status = VerificationStatus.REJECTED;
    reviewedBy = admin;
    reviewedAt = now;
    rejectionReason = reason;
  }

  public void revoke(User admin, Instant now, String reason) {
    requireStatus(VerificationStatus.APPROVED);
    status = VerificationStatus.REVOKED;
    revokedBy = admin;
    revokedAt = now;
    revocationReason = reason;
  }

  private void requireStatus(VerificationStatus expected) {
    if (status != expected) {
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
