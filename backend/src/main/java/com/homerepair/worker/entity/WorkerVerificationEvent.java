package com.homerepair.worker.entity;

import com.homerepair.user.entity.User;
import com.homerepair.worker.enums.VerificationAction;
import com.homerepair.worker.enums.VerificationStatus;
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

/** Append-only entry of the verification decision history. */
@Entity
@Table(name = "worker_verification_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkerVerificationEvent {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "worker_profile_id", nullable = false, updatable = false)
  private WorkerProfile profile;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "application_id", updatable = false)
  private WorkerVerificationApplication application;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "action", nullable = false, length = 20, updatable = false)
  private VerificationAction action;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "from_status", nullable = false, length = 20, updatable = false)
  private VerificationStatus fromStatus;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "to_status", nullable = false, length = 20, updatable = false)
  private VerificationStatus toStatus;

  @Column(name = "reason", length = 1000, updatable = false)
  private String reason;

  /** The worker for submissions, the administrator for decisions. */
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "actor_id", updatable = false)
  private User actor;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  public static WorkerVerificationEvent record(
      WorkerProfile profile,
      WorkerVerificationApplication application,
      VerificationAction action,
      VerificationStatus fromStatus,
      VerificationStatus toStatus,
      String reason,
      User actor,
      Instant now) {
    WorkerVerificationEvent event = new WorkerVerificationEvent();
    event.profile = profile;
    event.application = application;
    event.action = action;
    event.fromStatus = fromStatus;
    event.toStatus = toStatus;
    event.reason = reason;
    event.actor = actor;
    event.createdAt = now;
    return event;
  }
}
