package com.homerepair.booking.entity;

import com.homerepair.booking.enums.PhotoPhase;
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

/** A before/after photo of a completion report, stored privately without metadata. */
@Entity
@Table(name = "booking_completion_photos")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CompletionPhoto {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "report_id", nullable = false, updatable = false)
  private CompletionReport report;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "phase", nullable = false, length = 10, updatable = false)
  private PhotoPhase phase;

  @Column(name = "storage_key", nullable = false, length = 128, updatable = false)
  private String storageKey;

  @Column(name = "content_type", nullable = false, length = 50, updatable = false)
  private String contentType;

  @Column(name = "size_bytes", nullable = false, updatable = false)
  private long sizeBytes;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  CompletionPhoto(
      CompletionReport report,
      PhotoPhase phase,
      String storageKey,
      String contentType,
      long sizeBytes,
      Instant now) {
    this.report = report;
    this.phase = phase;
    this.storageKey = storageKey;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
    this.createdAt = now;
  }
}
