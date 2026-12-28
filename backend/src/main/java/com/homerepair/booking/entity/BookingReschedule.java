package com.homerepair.booking.entity;

import com.homerepair.booking.enums.ActorRole;
import com.homerepair.booking.enums.RescheduleStatus;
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

/** A proposed new appointment; applied only after the other party accepts it. */
@Entity
@Table(name = "booking_reschedules")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingReschedule {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "booking_id", nullable = false, updatable = false)
  private Booking booking;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "status", nullable = false, length = 20)
  private RescheduleStatus status;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "proposed_by_role", nullable = false, length = 20, updatable = false)
  private ActorRole proposedByRole;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "proposed_by_id", nullable = false, updatable = false)
  private User proposedBy;

  @Column(name = "previous_date", nullable = false, updatable = false)
  private LocalDate previousDate;

  @Column(name = "previous_time", nullable = false, updatable = false)
  private LocalTime previousTime;

  @Column(name = "proposed_date", nullable = false, updatable = false)
  private LocalDate proposedDate;

  @Column(name = "proposed_time", nullable = false, updatable = false)
  private LocalTime proposedTime;

  @Column(name = "duration_minutes", nullable = false, updatable = false)
  private int durationMinutes;

  @Column(name = "reason", nullable = false, length = 500, updatable = false)
  private String reason;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "responded_by_id")
  private User respondedBy;

  @Column(name = "responded_at")
  private Instant respondedAt;

  @Column(name = "response_note", length = 500)
  private String responseNote;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  BookingReschedule(
      Booking booking,
      Actor proposer,
      LocalDate date,
      LocalTime time,
      int durationMinutes,
      String reason,
      Instant now) {
    this.booking = booking;
    this.status = RescheduleStatus.PENDING;
    this.proposedByRole = proposer.role();
    this.proposedBy = proposer.user();
    this.previousDate = booking.getAppointmentDate();
    this.previousTime = booking.getAppointmentTime();
    this.proposedDate = date;
    this.proposedTime = time;
    this.durationMinutes = durationMinutes;
    this.reason = reason;
    this.createdAt = now;
  }

  public boolean expiredAt(Instant now) {
    Instant original = Booking.instantOf(previousDate, previousTime);
    Instant proposed = Booking.instantOf(proposedDate, proposedTime);
    return !now.isBefore(createdAt.plus(java.time.Duration.ofHours(24)))
        || proposed.isBefore(now.plus(java.time.Duration.ofMinutes(30)))
        || (original.isAfter(createdAt) && !now.isBefore(original));
  }

  boolean isPending() {
    return status == RescheduleStatus.PENDING;
  }

  void respond(RescheduleStatus result, User actor, String note, Instant now) {
    status = result;
    respondedBy = actor;
    respondedAt = now;
    responseNote = note;
  }
}
