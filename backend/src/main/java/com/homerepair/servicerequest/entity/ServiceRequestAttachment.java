package com.homerepair.servicerequest.entity;

import com.homerepair.servicerequest.enums.AttachmentMediaType;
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

/** A private photo or video of the problem. The file itself lives in the private file store. */
@Entity
@Table(name = "service_request_attachments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceRequestAttachment {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "service_request_id", nullable = false, updatable = false)
  private ServiceRequest request;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(name = "media_type", nullable = false, length = 10, updatable = false)
  private AttachmentMediaType mediaType;

  @Column(name = "storage_key", nullable = false, length = 128, updatable = false)
  private String storageKey;

  @Column(name = "content_type", nullable = false, length = 50, updatable = false)
  private String contentType;

  @Column(name = "original_filename", nullable = false, updatable = false)
  private String originalFilename;

  @Column(name = "size_bytes", nullable = false, updatable = false)
  private long sizeBytes;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  ServiceRequestAttachment(
      ServiceRequest request,
      AttachmentMediaType mediaType,
      String storageKey,
      String contentType,
      String originalFilename,
      long sizeBytes,
      Instant now) {
    this.request = request;
    this.mediaType = mediaType;
    this.storageKey = storageKey;
    this.contentType = contentType;
    this.originalFilename = originalFilename;
    this.sizeBytes = sizeBytes;
    this.createdAt = now;
  }
}
