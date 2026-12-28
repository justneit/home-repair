package com.homerepair.booking.entity;

import com.homerepair.booking.enums.AdjustmentStatus;
import com.homerepair.user.entity.User;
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
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A revised price proposed by the assigned worker after inspection. The amounts it replaces are
 * kept, and nothing is applied to the booking until the customer approves.
 */
@Entity
@Table(name = "booking_adjustments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingAdjustment {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "booking_id", nullable = false, updatable = false)
  private Booking booking;

  /** 1 for the first proposal of the booking, then 2, 3, ... */
  @Column(name = "proposal_number", nullable = false, updatable = false)
  private int proposalNumber;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 20)
  private AdjustmentStatus status;

  @Column(name = "previous_labor_cost", nullable = false, updatable = false)
  private long previousLaborCost;

  @Column(name = "previous_material_cost", nullable = false, updatable = false)
  private long previousMaterialCost;

  @Column(name = "previous_total", nullable = false, updatable = false)
  private long previousTotal;

  @Column(name = "labor_cost", nullable = false, updatable = false)
  private long laborCost;

  @Column(name = "material_cost", nullable = false, updatable = false)
  private long materialCost;

  @Column(name = "total", nullable = false, updatable = false)
  private long total;

  @Column(name = "reason", nullable = false, length = 1000, updatable = false)
  private String reason;

  private String evidenceKey;

  @Column(length = 64)
  private String evidenceType;

  public void attachEvidence(String key, String type) {
    evidenceKey = key;
    evidenceType = type;
  }

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "proposed_by_id", nullable = false, updatable = false)
  private User proposedBy;

  @Column(name = "proposed_at", nullable = false, updatable = false)
  private Instant proposedAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "decided_by_id")
  private User decidedBy;

  @Column(name = "decided_at")
  private Instant decidedAt;

  @Column(name = "decision_note", length = 500)
  private String decisionNote;

  BookingAdjustment(
      Booking booking,
      int proposalNumber,
      long laborCost,
      long materialCost,
      String reason,
      User proposedBy,
      Instant now) {
    this.booking = booking;
    this.proposalNumber = proposalNumber;
    this.status = AdjustmentStatus.PENDING;
    this.previousLaborCost = booking.getLaborCost();
    this.previousMaterialCost = booking.getMaterialCost();
    this.previousTotal = booking.getAgreedTotal();
    this.laborCost = laborCost;
    this.materialCost = materialCost;
    this.total = laborCost + materialCost;
    this.reason = reason;
    this.proposedBy = proposedBy;
    this.proposedAt = now;
  }

  boolean isPending() {
    return status == AdjustmentStatus.PENDING;
  }

  void decide(AdjustmentStatus decision, User actor, String note, Instant now) {
    status = decision;
    decidedBy = actor;
    decidedAt = now;
    decisionNote = note;
  }
}
