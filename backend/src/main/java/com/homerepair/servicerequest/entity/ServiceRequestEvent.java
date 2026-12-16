package com.homerepair.servicerequest.entity;

import com.homerepair.servicerequest.enums.ServiceRequestAction;
import com.homerepair.servicerequest.enums.ServiceRequestStatus;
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

/** Append-only entry of a request's activity history. */
@Entity
@Table(name = "service_request_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceRequestEvent {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "service_request_id", nullable = false, updatable = false)
  private ServiceRequest request;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "action", nullable = false, length = 20, updatable = false)
  private ServiceRequestAction action;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "from_status", length = 20, updatable = false)
  private ServiceRequestStatus fromStatus;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "to_status", nullable = false, length = 20, updatable = false)
  private ServiceRequestStatus toStatus;

  @Column(name = "note", length = 500, updatable = false)
  private String note;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "actor_id", updatable = false)
  private User actor;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  ServiceRequestEvent(
      ServiceRequest request,
      ServiceRequestAction action,
      ServiceRequestStatus fromStatus,
      ServiceRequestStatus toStatus,
      String note,
      User actor,
      Instant now) {
    this.request = request;
    this.action = action;
    this.fromStatus = fromStatus;
    this.toStatus = toStatus;
    this.note = note;
    this.actor = actor;
    this.createdAt = now;
  }
}
