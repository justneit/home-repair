package com.homerepair.worker.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.servicecategory.entity.ServiceCategory;
import com.homerepair.servicecategory.service.ServiceCategoryService;
import com.homerepair.storage.FileKind;
import com.homerepair.storage.FileStorageService;
import com.homerepair.storage.UploadedFileValidator;
import com.homerepair.storage.UploadedFileValidator.ValidatedFile;
import com.homerepair.user.entity.User;
import com.homerepair.user.validation.ContactNormalizer;
import com.homerepair.worker.dto.ApplicationData;
import com.homerepair.worker.dto.ApplicationFiles;
import com.homerepair.worker.ekyc.EkycService;
import com.homerepair.worker.entity.WorkerProfile;
import com.homerepair.worker.entity.WorkerVerificationApplication;
import com.homerepair.worker.entity.WorkerVerificationDocument;
import com.homerepair.worker.entity.WorkerVerificationEvent;
import com.homerepair.worker.enums.DocumentType;
import com.homerepair.worker.enums.VerificationAction;
import com.homerepair.worker.enums.VerificationStatus;
import com.homerepair.worker.repository.WorkerVerificationApplicationRepository;
import com.homerepair.worker.repository.WorkerVerificationEventRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Validates and persists verification applications; shared by worker registration and resubmission.
 * Validation ({@link #prepare}) runs completely before anything is written, and {@link #submit}
 * must run in the caller's transaction so that a failure rolls back the account, the application
 * and the stored files together.
 */
@Service
public class ApplicationSubmissionService {

  public static final int MIN_AGE = 18;
  public static final int MAX_AGE = 100;
  public static final int MAX_CERTIFICATES = 5;

  /** Ages are counted in Vietnamese local time. */
  private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private static final String STORAGE_AREA = "worker-documents";
  private static final Map<DocumentType, String> REQUIRED_PARTS = new EnumMap<>(DocumentType.class);

  static {
    REQUIRED_PARTS.put(DocumentType.PROFILE_PHOTO, "profilePhoto");
    REQUIRED_PARTS.put(DocumentType.ID_CARD_FRONT, "idCardFront");
    REQUIRED_PARTS.put(DocumentType.ID_CARD_BACK, "idCardBack");
    REQUIRED_PARTS.put(DocumentType.PORTRAIT, "portrait");
  }

  private final ServiceCategoryService categoryService;
  private final UploadedFileValidator fileValidator;
  private final FileStorageService storage;
  private final WorkerVerificationApplicationRepository applicationRepository;
  private final WorkerVerificationEventRepository eventRepository;
  private final Clock clock;
  private final BusinessNotifications notifications;
  private final EkycService ekyc;

  public ApplicationSubmissionService(
      ServiceCategoryService categoryService,
      UploadedFileValidator fileValidator,
      FileStorageService storage,
      WorkerVerificationApplicationRepository applicationRepository,
      WorkerVerificationEventRepository eventRepository,
      Clock clock,
      BusinessNotifications notifications,
      EkycService ekyc) {
    this.ekyc = ekyc;
    this.notifications = notifications;
    this.categoryService = categoryService;
    this.fileValidator = fileValidator;
    this.storage = storage;
    this.applicationRepository = applicationRepository;
    this.eventRepository = eventRepository;
    this.clock = clock;
  }

  /** A fully validated application whose files are still in memory. */
  public record PreparedApplication(
      ApplicationData data,
      Set<ServiceCategory> categories,
      Map<DocumentType, ValidatedFile> newFiles,
      List<ValidatedFile> newCertificates,
      List<WorkerVerificationDocument> keptDocuments) {}

  /**
   * Validates the data and files. For a resubmission ({@code previous} not null) a missing required
   * file keeps the previous one, and if no certificates are uploaded the previous ones are kept.
   *
   * @throws ApiException VALIDATION_ERROR with every problem found
   */
  public PreparedApplication prepare(
      ApplicationData data, ApplicationFiles files, WorkerVerificationApplication previous) {
    Map<String, String> errors = new LinkedHashMap<>();
    validateAge(data.dateOfBirth(), errors);

    Map<DocumentType, ValidatedFile> newFiles = new EnumMap<>(DocumentType.class);
    List<WorkerVerificationDocument> kept = new ArrayList<>();
    for (Map.Entry<DocumentType, String> part : REQUIRED_PARTS.entrySet()) {
      // With eKYC the face photo taken on the spot replaces the portrait.
      if (part.getKey() == DocumentType.PORTRAIT && ekyc.enabled()) continue;
      MultipartFile upload = partFor(files, part.getKey());
      WorkerVerificationDocument previousDocument = previousDocument(previous, part.getKey());
      if ((upload == null || upload.isEmpty()) && previousDocument != null) {
        kept.add(previousDocument);
        continue;
      }
      ValidatedFile file =
          fileValidator.validate(upload, UploadedFileValidator.IMAGES, part.getValue(), errors);
      if (file != null) {
        newFiles.put(part.getKey(), file);
      }
    }

    prepareFacePhoto(files.facePhoto(), previous, newFiles, kept, errors);

    List<ValidatedFile> certificates = new ArrayList<>();
    if (files.certificates().size() > MAX_CERTIFICATES) {
      errors.put("certificates", "At most " + MAX_CERTIFICATES + " certificates are allowed");
    } else if (files.certificates().isEmpty() && previous != null) {
      previous.getDocuments().stream()
          .filter(d -> d.getDocumentType() == DocumentType.CERTIFICATE)
          .forEach(kept::add);
    } else {
      for (int i = 0; i < files.certificates().size(); i++) {
        ValidatedFile file =
            fileValidator.validate(
                files.certificates().get(i),
                UploadedFileValidator.IMAGES_AND_PDF,
                "certificates[" + i + "]",
                errors);
        if (file != null) {
          certificates.add(file);
        }
      }
    }

    if (!errors.isEmpty()) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR, errors);
    }
    Set<ServiceCategory> categories = categoryService.requireActive(data.serviceCategoryIds());
    ApplicationData normalized =
        new ApplicationData(
            ContactNormalizer.normalizeFullName(data.fullName()),
            data.serviceCategoryIds(),
            data.yearsOfExperience(),
            data.introduction(),
            data.serviceAreas(),
            data.dateOfBirth(),
            data.residentialAddress());
    return new PreparedApplication(normalized, categories, newFiles, certificates, kept);
  }

  /** Without eKYC the photo would serve no purpose, so it is neither required nor stored. */
  private void prepareFacePhoto(
      MultipartFile upload,
      WorkerVerificationApplication previous,
      Map<DocumentType, ValidatedFile> newFiles,
      List<WorkerVerificationDocument> kept,
      Map<String, String> errors) {
    if (!ekyc.enabled()) return;
    WorkerVerificationDocument previousPhoto = previousDocument(previous, DocumentType.FACE_PHOTO);
    if ((upload == null || upload.isEmpty()) && previousPhoto != null) {
      kept.add(previousPhoto);
      return;
    }
    ValidatedFile photo =
        fileValidator.validate(upload, UploadedFileValidator.IMAGES, "facePhoto", errors);
    if (photo != null) newFiles.put(DocumentType.FACE_PHOTO, photo);
  }

  /**
   * Stores the files and persists a PENDING application for the (locked) profile, moves the profile
   * to PENDING and records the history entry.
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public WorkerVerificationApplication submit(
      WorkerProfile profile, User worker, PreparedApplication prepared) {
    Instant now = now();
    VerificationStatus previousStatus =
        profile.getCurrentApplication() == null
            ? profile.getVerificationStatus()
            : profile.getCurrentApplication().getStatus();
    ApplicationData data = prepared.data();
    WorkerVerificationApplication application =
        WorkerVerificationApplication.submit(
            profile,
            data.fullName(),
            data.dateOfBirth(),
            data.residentialAddress(),
            data.yearsOfExperience(),
            data.introduction(),
            prepared.categories(),
            data.serviceAreas(),
            now);

    List<DocumentType> singleDocuments = new ArrayList<>(REQUIRED_PARTS.keySet());
    singleDocuments.add(DocumentType.FACE_PHOTO);
    for (DocumentType type : singleDocuments) {
      ValidatedFile file = prepared.newFiles().get(type);
      if (file != null) {
        application.addDocument(storeDocument(type, file));
      } else {
        prepared.keptDocuments().stream()
            .filter(d -> d.getDocumentType() == type)
            .findFirst()
            .ifPresent(d -> application.addDocument(d.copy()));
      }
    }
    for (ValidatedFile certificate : prepared.newCertificates()) {
      application.addDocument(storeDocument(DocumentType.CERTIFICATE, certificate));
    }
    prepared.keptDocuments().stream()
        .filter(d -> d.getDocumentType() == DocumentType.CERTIFICATE)
        .forEach(d -> application.addDocument(d.copy()));

    applicationRepository.saveAndFlush(application);
    ekyc.enqueue(application.getId());
    profile.submitted(application);
    eventRepository.save(
        WorkerVerificationEvent.record(
            profile,
            application,
            VerificationAction.SUBMITTED,
            previousStatus,
            VerificationStatus.PENDING,
            null,
            worker,
            now));
    notifications.admins(
        worker.getId(),
        "verification-submitted:" + application.getId(),
        "Có hồ sơ xác minh thợ mới cần duyệt",
        "/admin/worker-verifications/" + application.getId(),
        now);
    return application;
  }

  private WorkerVerificationDocument storeDocument(DocumentType type, ValidatedFile file) {
    String key = storage.store(STORAGE_AREA, file);
    FileKind kind = file.kind();
    return WorkerVerificationDocument.create(
        type, key, file.originalFilename(), kind.contentType(), file.content().length);
  }

  private void validateAge(LocalDate dateOfBirth, Map<String, String> errors) {
    LocalDate today = LocalDate.now(clock.withZone(BUSINESS_ZONE));
    if (dateOfBirth.plusYears(MIN_AGE).isAfter(today)) {
      errors.put("dateOfBirth", "You must be at least " + MIN_AGE + " years old");
    } else if (dateOfBirth.isBefore(today.minusYears(MAX_AGE))) {
      errors.put("dateOfBirth", "Invalid date of birth");
    }
  }

  private static MultipartFile partFor(ApplicationFiles files, DocumentType type) {
    return switch (type) {
      case PROFILE_PHOTO -> files.profilePhoto();
      case ID_CARD_FRONT -> files.idCardFront();
      case ID_CARD_BACK -> files.idCardBack();
      case PORTRAIT -> files.portrait();
      case FACE_PHOTO -> files.facePhoto();
      case FACE_VIDEO, CERTIFICATE ->
          throw new IllegalArgumentException("Not a single upload: " + type);
    };
  }

  private static WorkerVerificationDocument previousDocument(
      WorkerVerificationApplication previous, DocumentType type) {
    if (previous == null) {
      return null;
    }
    return previous.getDocuments().stream()
        .filter(d -> d.getDocumentType() == type)
        .findFirst()
        .orElse(null);
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }
}
