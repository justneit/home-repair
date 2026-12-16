package com.homerepair.booking.entity;

import com.homerepair.booking.enums.ActorRole;
import com.homerepair.booking.enums.BookingAction;
import com.homerepair.booking.enums.BookingStatus;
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

/** Append-only entry of a booking's history: who did what, when, and why. */
@Entity
@Table(name = "booking_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BookingEvent {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "booking_id", nullable = false, updatable = false)
  private Booking booking;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "action", nullable = false, length = 30, updatable = false)
  private BookingAction action;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "from_status", length = 30, updatable = false)
  private BookingStatus fromStatus;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "to_status", nullable = false, length = 30, updatable = false)
  private BookingStatus toStatus;

  @Column(name = "note", length = 1000, updatable = false)
  private String note;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "actor_id", updatable = false)
  private User actor;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "actor_role", nullable = false, length = 20, updatable = false)
  private ActorRole actorRole;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  BookingEvent(
      Booking booking,
      BookingAction action,
      BookingStatus fromStatus,
      String note,
      Actor actor,
      Instant now) {
    this.booking = booking;
    this.action = action;
    this.fromStatus = fromStatus;
    this.toStatus = booking.getStatus();
    this.note = note;
    this.actor = actor.user();
    this.actorRole = actor.role();
    this.createdAt = now;
  }
}
