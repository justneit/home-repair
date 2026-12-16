package com.homerepair.booking.entity;

import com.homerepair.booking.enums.PhotoPhase;
import com.homerepair.booking.enums.ReportStatus;
import com.homerepair.user.entity.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The worker's report of the repair results with a snapshot of the approved price at submission. A
 * new report is submitted after the customer reported unresolved issues; earlier ones are kept.
 */
@Entity
@Table(name = "booking_completion_reports")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CompletionReport {

  /** What the worker reports. */
  public record Content(String workSummary, String notes, String warrantyInfo) {}

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "booking_id", nullable = false, updatable = false)
  private Booking booking;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 20)
  private ReportStatus status;

  @Column(name = "work_summary", nullable = false, length = 2000, updatable = false)
  private String workSummary;

  @Column(name = "notes", length = 1000, updatable = false)
  private String notes;

  @Column(name = "warranty_info", length = 500, updatable = false)
  private String warrantyInfo;

  @Column(name = "labor_cost", nullable = false, updatable = false)
  private long laborCost;

  @Column(name = "material_cost", nullable = false, updatable = false)
  private long materialCost;

  @Column(name = "total", nullable = false, updatable = false)
  private long total;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "submitted_by_id", nullable = false, updatable = false)
  private User submittedBy;

  @Column(name = "submitted_at", nullable = false, updatable = false)
  private Instant submittedAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "reviewed_by_id")
  private User reviewedBy;

  @Column(name = "reviewed_at")
  private Instant reviewedAt;

  @Column(name = "customer_feedback", length = 1000)
  private String customerFeedback;

  @Getter(AccessLevel.NONE)
  @OneToMany(mappedBy = "report", cascade = CascadeType.PERSIST)
  @OrderBy("id")
  @BatchSize(size = 20)
  private List<CompletionPhoto> photos = new ArrayList<>();

  CompletionReport(Booking booking, Content content, User submittedBy, Instant now) {
    this.booking = booking;
    this.status = ReportStatus.SUBMITTED;
    this.workSummary = content.workSummary();
    this.notes = content.notes();
    this.warrantyInfo = content.warrantyInfo();
    this.laborCost = booking.getLaborCost();
    this.materialCost = booking.getMaterialCost();
    this.total = booking.getAgreedTotal();
    this.submittedBy = submittedBy;
    this.submittedAt = now;
  }

  public void addPhoto(
      PhotoPhase phase, String storageKey, String contentType, long sizeBytes, Instant now) {
    photos.add(new CompletionPhoto(this, phase, storageKey, contentType, sizeBytes, now));
  }

  public List<CompletionPhoto> getPhotos() {
    return Collections.unmodifiableList(photos);
  }

  boolean isSubmitted() {
    return status == ReportStatus.SUBMITTED;
  }

  void review(ReportStatus result, User actor, String feedback, Instant now) {
    status = result;
    reviewedBy = actor;
    reviewedAt = now;
    customerFeedback = feedback;
  }
}
