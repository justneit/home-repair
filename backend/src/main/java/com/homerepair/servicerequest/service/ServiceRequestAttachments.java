package com.homerepair.servicerequest.service;

import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.entity.ServiceRequestAttachment;
import com.homerepair.servicerequest.enums.AttachmentMediaType;
import com.homerepair.storage.FileKind;
import com.homerepair.storage.FileStorageService;
import com.homerepair.storage.PhotoSanitizer;
import com.homerepair.storage.StorageProperties;
import com.homerepair.storage.UploadedFileValidator;
import com.homerepair.storage.UploadedFileValidator.ValidatedFile;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates and stores request attachments. Formats are detected from the content; photos are
 * re-encoded without metadata (e.g. GPS location) before they are stored.
 */
@Component
class ServiceRequestAttachments {

  static final String FIELD = "attachments";
  static final int MAX_FILES = 6;
  static final int MAX_VIDEOS = 1;
  private static final int MAX_PHOTO_SIDE = 1920;
  private static final String STORAGE_AREA = "service-requests";
  private static final Set<FileKind> FORMATS =
      Set.of(FileKind.JPEG, FileKind.PNG, FileKind.WEBP, FileKind.MP4, FileKind.MOV, FileKind.WEBM);

  private final UploadedFileValidator validator;
  private final FileStorageService storage;
  private final long maxImageSize;
  private final long maxVideoSize;

  ServiceRequestAttachments(
      UploadedFileValidator validator,
      FileStorageService storage,
      StorageProperties storageProperties,
      ServiceRequestProperties properties) {
    this.validator = validator;
    this.storage = storage;
    this.maxImageSize = storageProperties.maxFileSize().toBytes();
    this.maxVideoSize = properties.maxVideoSize().toBytes();
  }

  /**
   * Validates new uploads against the files the request keeps. Problems are added to {@code
   * errors}; the returned list is only complete when no error was added.
   */
  List<ValidatedFile> validate(
      List<MultipartFile> files, List<ServiceRequestAttachment> kept, Map<String, String> errors) {
    List<MultipartFile> uploads =
        files == null ? List.of() : files.stream().filter(file -> !file.isEmpty()).toList();
    if (kept.size() + uploads.size() > MAX_FILES) {
      errors.putIfAbsent(FIELD, "Tối đa " + MAX_FILES + " ảnh hoặc video cho mỗi yêu cầu.");
      return List.of();
    }
    List<ValidatedFile> valid = new ArrayList<>();
    long videos =
        kept.stream().filter(file -> file.getMediaType() == AttachmentMediaType.VIDEO).count();
    for (MultipartFile upload : uploads) {
      ValidatedFile file =
          validator.validate(
              upload, FORMATS, FIELD, new HashMap<>(), Math.max(maxImageSize, maxVideoSize));
      if (file == null || (file.kind().isImage() && upload.getSize() > maxImageSize)) {
        errors.putIfAbsent(
            FIELD,
            "Chỉ nhận ảnh JPG, PNG, WebP (tối đa %d MB) hoặc video MP4, MOV, WebM (tối đa %d MB)."
                .formatted(megabytes(maxImageSize), megabytes(maxVideoSize)));
        continue;
      }
      if (file.kind().isVideo() && ++videos > MAX_VIDEOS) {
        errors.putIfAbsent(FIELD, "Mỗi yêu cầu chỉ đính kèm tối đa " + MAX_VIDEOS + " video.");
        continue;
      }
      valid.add(file);
    }
    return valid;
  }

  /** Stores the files and attaches them. Requires a transaction (files are removed on rollback). */
  void store(ServiceRequest request, List<ValidatedFile> files, Instant now) {
    for (ValidatedFile file : files) {
      ValidatedFile stored =
          file.kind().isImage()
              ? PhotoSanitizer.withoutMetadata(file.content(), file.kind(), MAX_PHOTO_SIDE, FIELD)
              : file;
      String key = storage.store(STORAGE_AREA, stored);
      request.attach(
          file.kind().isVideo() ? AttachmentMediaType.VIDEO : AttachmentMediaType.IMAGE,
          key,
          stored.kind().contentType(),
          renamed(file.originalFilename(), stored.kind()),
          stored.content().length,
          now);
    }
  }

  void delete(ServiceRequest request, ServiceRequestAttachment attachment) {
    request.detach(attachment);
    storage.deleteAfterCommit(attachment.getStorageKey());
  }

  byte[] read(ServiceRequestAttachment attachment) {
    return storage.read(attachment.getStorageKey());
  }

  /** Keeps the customer's file name but matches the extension to the stored format. */
  private static String renamed(String filename, FileKind kind) {
    int dot = filename.lastIndexOf('.');
    String base = dot > 0 ? filename.substring(0, dot) : filename;
    String name = base + "." + kind.extension();
    return name.length() > 255 ? name.substring(name.length() - 255) : name;
  }

  private static long megabytes(long bytes) {
    return bytes / (1024 * 1024);
  }
}
