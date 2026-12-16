package com.homerepair.worker.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.storage.FileStorageService;
import com.homerepair.worker.entity.WorkerVerificationDocument;
import com.homerepair.worker.repository.WorkerVerificationDocumentRepository;
import java.io.UncheckedIOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Serves verification documents to their owner and to administrators only. Documents are looked up
 * by database id; the storage key is never taken from the request.
 */
@Service
public class WorkerDocumentService {

  private static final Logger log = LoggerFactory.getLogger(WorkerDocumentService.class);

  private final WorkerVerificationDocumentRepository documentRepository;
  private final FileStorageService storage;

  public WorkerDocumentService(
      WorkerVerificationDocumentRepository documentRepository, FileStorageService storage) {
    this.documentRepository = documentRepository;
    this.storage = storage;
  }

  public record DocumentContent(byte[] content, String contentType, String filename) {}

  /** Another worker's document is reported as not found, so ids cannot be probed. */
  @Transactional(readOnly = true)
  public DocumentContent loadForOwner(Long documentId, Long userId) {
    WorkerVerificationDocument document =
        documentRepository
            .findWithOwnerById(documentId)
            .filter(d -> d.getApplication().getProfile().getUser().getId().equals(userId))
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    return read(document);
  }

  @Transactional(readOnly = true)
  public DocumentContent loadForAdmin(Long documentId) {
    WorkerVerificationDocument document =
        documentRepository
            .findWithOwnerById(documentId)
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    return read(document);
  }

  private DocumentContent read(WorkerVerificationDocument document) {
    try {
      return new DocumentContent(
          storage.read(document.getStorageKey()),
          document.getContentType(),
          document.getOriginalFilename());
    } catch (UncheckedIOException | IllegalArgumentException ex) {
      log.error("Stored file of document {} is missing or unreadable", document.getId(), ex);
      throw new ApiException(ErrorCode.NOT_FOUND);
    }
  }
}
