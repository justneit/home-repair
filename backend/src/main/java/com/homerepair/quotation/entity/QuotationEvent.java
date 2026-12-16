package com.homerepair.quotation.entity;

import com.homerepair.quotation.enums.QuotationAction;
import com.homerepair.quotation.enums.QuotationStatus;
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
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Append-only history entry with a snapshot of the quotation's content at that moment. */
@Entity
@Table(name = "quotation_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuotationEvent {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "quotation_id", nullable = false, updatable = false)
  private Quotation quotation;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "action", nullable = false, length = 20, updatable = false)
  private QuotationAction action;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "from_status", length = 20, updatable = false)
  private QuotationStatus fromStatus;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "to_status", nullable = false, length = 20, updatable = false)
  private QuotationStatus toStatus;

  @Column(name = "revision", nullable = false, updatable = false)
  private int revision;

  @Column(name = "labor_cost", nullable = false, updatable = false)
  private long laborCost;

  @Column(name = "material_cost", nullable = false, updatable = false)
  private long materialCost;

  @Column(name = "inspection_fee", updatable = false)
  private Long inspectionFee;

  @Column(name = "estimated_total", nullable = false, updatable = false)
  private long estimatedTotal;

  @Column(name = "approach", nullable = false, length = 2000, updatable = false)
  private String approach;

  @Column(name = "appointment_date", nullable = false, updatable = false)
  private LocalDate appointmentDate;

  @Column(name = "appointment_time", nullable = false, updatable = false)
  private LocalTime appointmentTime;

  @Column(name = "duration_minutes", nullable = false, updatable = false)
  private int durationMinutes;

  @Column(name = "notes", length = 1000, updatable = false)
  private String notes;

  @Column(name = "note", length = 500, updatable = false)
  private String note;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "actor_id", updatable = false)
  private User actor;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  QuotationEvent(
      Quotation quotation,
      QuotationAction action,
      QuotationStatus fromStatus,
      String note,
      User actor,
      Instant now) {
    this.quotation = quotation;
    this.action = action;
    this.fromStatus = fromStatus;
    this.toStatus = quotation.getStatus();
    this.revision = quotation.getRevision();
    this.laborCost = quotation.getLaborCost();
    this.materialCost = quotation.getMaterialCost();
    this.inspectionFee = quotation.getInspectionFee();
    this.estimatedTotal = quotation.getEstimatedTotal();
    this.approach = quotation.getApproach();
    this.appointmentDate = quotation.getAppointmentDate();
    this.appointmentTime = quotation.getAppointmentTime();
    this.durationMinutes = quotation.getDurationMinutes();
    this.notes = quotation.getNotes();
    this.note = note;
    this.actor = actor;
    this.createdAt = now;
  }
}
