package com.homerepair.worker.entity;

import com.homerepair.worker.enums.DocumentType;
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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Metadata of an uploaded file. The content lives in private file storage under storageKey. */
@Entity
@Table(name = "worker_verification_documents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkerVerificationDocument {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "application_id", nullable = false, updatable = false)
  private WorkerVerificationApplication application;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "document_type", nullable = false, length = 30, updatable = false)
  private DocumentType documentType;

  @Column(name = "storage_key", nullable = false, updatable = false)
  private String storageKey;

  @Column(name = "original_filename", nullable = false, updatable = false)
  private String originalFilename;

  @Column(name = "content_type", nullable = false, length = 100, updatable = false)
  private String contentType;

  @Column(name = "size_bytes", nullable = false, updatable = false)
  private long sizeBytes;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  public static WorkerVerificationDocument create(
      DocumentType documentType,
      String storageKey,
      String originalFilename,
      String contentType,
      long sizeBytes) {
    WorkerVerificationDocument document = new WorkerVerificationDocument();
    document.documentType = documentType;
    document.storageKey = storageKey;
    document.originalFilename = originalFilename;
    document.contentType = contentType;
    document.sizeBytes = sizeBytes;
    return document;
  }

  /** A copy for a resubmission that keeps this (immutable) file. */
  public WorkerVerificationDocument copy() {
    return create(documentType, storageKey, originalFilename, contentType, sizeBytes);
  }

  void attachTo(WorkerVerificationApplication application) {
    this.application = application;
  }

  @PrePersist
  void onCreate() {
    createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
  }
}
