package com.homerepair.booking.service;

import com.homerepair.booking.entity.CompletionPhoto;
import com.homerepair.booking.entity.CompletionReport;
import com.homerepair.booking.enums.PhotoPhase;
import com.homerepair.storage.FileStorageService;
import com.homerepair.storage.PhotoSanitizer;
import com.homerepair.storage.UploadedFileValidator;
import com.homerepair.storage.UploadedFileValidator.ValidatedFile;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Optional before/after photos of a completion report: JPEG/PNG/WebP detected from the content,
 * re-encoded without metadata (e.g. GPS) and stored privately. Served only to the booking's
 * customer and assigned worker.
 */
@Component
class BookingPhotos {

  static final int MAX_PER_PHASE = 6;
  private static final int MAX_PHOTO_SIDE = 1920;
  private static final String STORAGE_AREA = "booking-photos";

  private final UploadedFileValidator validator;
  private final FileStorageService storage;

  BookingPhotos(UploadedFileValidator validator, FileStorageService storage) {
    this.validator = validator;
    this.storage = storage;
  }

  /** Validates uploads of one phase; problems go to {@code errors} under {@code field}. */
  List<ValidatedFile> validate(
      List<MultipartFile> files, String field, Map<String, String> errors) {
    List<MultipartFile> uploads =
        files == null ? List.of() : files.stream().filter(file -> !file.isEmpty()).toList();
    if (uploads.size() > MAX_PER_PHASE) {
      errors.putIfAbsent(field, "Tối đa " + MAX_PER_PHASE + " ảnh mỗi loại.");
      return List.of();
    }
    List<ValidatedFile> valid = new ArrayList<>();
    for (MultipartFile upload : uploads) {
      ValidatedFile file =
          validator.validate(upload, UploadedFileValidator.IMAGES, field, new HashMap<>());
      if (file == null) {
        errors.putIfAbsent(field, "Chỉ nhận ảnh JPG, PNG hoặc WebP, tối đa 5 MB mỗi ảnh.");
        continue;
      }
      valid.add(file);
    }
    return valid;
  }

  /** Stores the photos and attaches them. Requires a transaction (removed on rollback). */
  void store(CompletionReport report, PhotoPhase phase, List<ValidatedFile> files, Instant now) {
    for (ValidatedFile file : files) {
      ValidatedFile clean =
          PhotoSanitizer.withoutMetadata(file.content(), file.kind(), MAX_PHOTO_SIDE, "photos");
      String key = storage.store(STORAGE_AREA, clean);
      report.addPhoto(phase, key, clean.kind().contentType(), clean.content().length, now);
    }
  }

  void evidence(com.homerepair.booking.entity.BookingAdjustment adjustment, MultipartFile upload) {
    if (upload == null || upload.isEmpty()) {
      if (adjustment.getTotal() > adjustment.getPreviousTotal())
        throw new com.homerepair.common.exception.ApiException(
            com.homerepair.common.exception.ErrorCode.VALIDATION_ERROR,
            Map.of("evidence", "Cần ảnh hiện trạng khi tăng giá."));
      return;
    }
    var errors = new HashMap<String, String>();
    var files = validate(List.of(upload), "evidence", errors);
    if (!errors.isEmpty())
      throw new com.homerepair.common.exception.ApiException(
          com.homerepair.common.exception.ErrorCode.VALIDATION_ERROR, errors);
    var file = files.getFirst();
    var clean =
        PhotoSanitizer.withoutMetadata(file.content(), file.kind(), MAX_PHOTO_SIDE, "evidence");
    adjustment.attachEvidence(storage.store(STORAGE_AREA, clean), clean.kind().contentType());
  }

  byte[] readEvidence(String key) {
    return storage.read(key);
  }

  byte[] read(CompletionPhoto photo) {
    return storage.read(photo.getStorageKey());
  }
}
