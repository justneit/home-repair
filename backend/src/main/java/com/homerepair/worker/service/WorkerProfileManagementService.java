package com.homerepair.worker.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicecategory.entity.ServiceCategory;
import com.homerepair.storage.FileKind;
import com.homerepair.storage.FileStorageService;
import com.homerepair.storage.PhotoSanitizer;
import com.homerepair.storage.UploadedFileValidator;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import com.homerepair.user.repository.UserRepository;
import com.homerepair.user.service.UserService;
import com.homerepair.worker.dto.CategorySummary;
import com.homerepair.worker.dto.WorkerProfiles.AreaSelection;
import com.homerepair.worker.dto.WorkerProfiles.AreasUpdate;
import com.homerepair.worker.dto.WorkerProfiles.AvailabilityUpdate;
import com.homerepair.worker.dto.WorkerProfiles.ContactUpdate;
import com.homerepair.worker.dto.WorkerProfiles.IntroductionUpdate;
import com.homerepair.worker.dto.WorkerProfiles.PortfolioItem;
import com.homerepair.worker.dto.WorkerProfiles.PortfolioUpdate;
import com.homerepair.worker.dto.WorkerProfiles.PrivateProfile;
import com.homerepair.worker.dto.WorkerProfiles.PublicCategory;
import com.homerepair.worker.dto.WorkerProfiles.PublicProfile;
import com.homerepair.worker.dto.WorkerProfiles.ServiceArea;
import com.homerepair.worker.entity.WorkerPortfolioItem;
import com.homerepair.worker.entity.WorkerProfile;
import com.homerepair.worker.entity.WorkerServiceArea;
import com.homerepair.worker.entity.WorkerVerificationApplication;
import com.homerepair.worker.entity.WorkerVerificationDocument;
import com.homerepair.worker.enums.DocumentType;
import com.homerepair.worker.enums.VerificationStatus;
import com.homerepair.worker.repository.WorkerPortfolioRepository;
import com.homerepair.worker.repository.WorkerProfileRepository;
import com.homerepair.worker.service.WorkerDocumentService.DocumentContent;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class WorkerProfileManagementService {
  private static final int PORTFOLIO_LIMIT = 12;
  private static final Set<FileKind> PORTFOLIO_FORMATS = Set.of(FileKind.JPEG, FileKind.PNG);

  private final WorkerProfileRepository profiles;
  private final WorkerPortfolioRepository portfolio;
  private final WorkerServiceAreas areas;
  private final UserRepository users;
  private final UserService contacts;
  private final FileStorageService storage;
  private final UploadedFileValidator uploads;

  public WorkerProfileManagementService(
      WorkerProfileRepository profiles,
      WorkerPortfolioRepository portfolio,
      WorkerServiceAreas areas,
      UserRepository users,
      UserService contacts,
      FileStorageService storage,
      UploadedFileValidator uploads) {
    this.profiles = profiles;
    this.portfolio = portfolio;
    this.areas = areas;
    this.users = users;
    this.contacts = contacts;
    this.storage = storage;
    this.uploads = uploads;
  }

  @Transactional(readOnly = true)
  public PrivateProfile mine(AuthenticatedUser principal) {
    User user = requireActive(users.findById(principal.id()), principal);
    WorkerProfile profile =
        profiles.findByUserId(user.getId()).orElseThrow(WorkerProfileManagementService::notFound);
    WorkerVerificationApplication latest = profile.getCurrentApplication();
    WorkerVerificationApplication base =
        profile.getApprovedApplication() != null ? profile.getApprovedApplication() : latest;
    return new PrivateProfile(
        profile.getId(),
        base == null ? user.getFullName() : base.getFullName(),
        user.getEmail(),
        user.getPhoneNumber(),
        base == null ? null : base.getDateOfBirth(),
        base == null ? null : base.getResidentialAddress(),
        profile.getVerificationStatus(),
        latest == null ? null : latest.getStatus(),
        profile.getAvailability(),
        introduction(profile, base),
        base == null ? null : base.getYearsOfExperience(),
        categories(base),
        areas.list(profile, base),
        profilePhoto(base).map(WorkerVerificationDocument::getId).orElse(null),
        portfolioItems(profile));
  }

  public void updateContact(AuthenticatedUser principal, ContactUpdate update) {
    contacts.updatePhone(lockUser(principal), update.phoneNumber());
  }

  public void updateIntroduction(AuthenticatedUser principal, IntroductionUpdate update) {
    lockProfile(principal).updateIntroduction(update.introduction().strip());
  }

  public void updateAreas(AuthenticatedUser principal, AreasUpdate update) {
    Set<WorkerServiceArea> selected = new HashSet<>();
    for (AreaSelection selection : update.areas()) {
      var area =
          new WorkerServiceArea(
              selection.provinceCode(), selection.wardCode() == null ? "" : selection.wardCode());
      areas.validate(area);
      selected.add(area);
    }
    // A province-wide selection already covers its individual wards.
    selected.removeIf(area ->
        !area.wardCode().isEmpty()
            && selected.contains(new WorkerServiceArea(area.provinceCode(), "")));
    lockProfile(principal).replaceServiceAreas(selected);
  }

  public void updateAvailability(AuthenticatedUser principal, AvailabilityUpdate update) {
    lockProfile(principal).updateAvailability(update.availability());
  }

  public PortfolioItem addPortfolio(
      AuthenticatedUser principal, PortfolioUpdate update, MultipartFile file) {
    WorkerProfile profile = lockProfile(principal);
    if (portfolio.countByProfileId(profile.getId()) >= PORTFOLIO_LIMIT) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("photo", "Đã đạt giới hạn 12 ảnh."));
    }
    var validated = uploads.validate(file, PORTFOLIO_FORMATS, "photo", new HashMap<>());
    if (validated == null) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("photo", "Chọn ảnh JPG hoặc PNG hợp lệ, có kích thước cho phép."));
    }
    var photo = PhotoSanitizer.png(validated.content(), validated.kind(), 1600, "photo");
    String key = storage.store("worker-portfolio", photo);
    return item(
        portfolio.save(
            new WorkerPortfolioItem(profile, key, update.title(), update.description())));
  }

  public PortfolioItem updatePortfolio(
      AuthenticatedUser principal, Long id, PortfolioUpdate update) {
    WorkerPortfolioItem item = findItem(lockProfile(principal), id);
    item.update(update.title(), update.description());
    return item(item);
  }

  public void deletePortfolio(AuthenticatedUser principal, Long id) {
    WorkerPortfolioItem item = findItem(lockProfile(principal), id);
    portfolio.delete(item);
    storage.deleteAfterCommit(item.getStorageKey());
  }

  @Transactional(readOnly = true)
  public DocumentContent myPortfolioPhoto(AuthenticatedUser principal, Long id) {
    User user = requireActive(users.findById(principal.id()), principal);
    WorkerProfile profile =
        profiles.findByUserId(user.getId()).orElseThrow(WorkerProfileManagementService::notFound);
    return portfolioPhoto(profile, id);
  }

  @Transactional(readOnly = true)
  public PublicProfile publicProfile(Long id) {
    WorkerProfile profile = published(id);
    WorkerVerificationApplication approved = profile.getApprovedApplication();
    List<PublicCategory> categories =
        categories(approved).stream()
            .filter(CategorySummary::active)
            .map(category -> new PublicCategory(category.id(), category.name()))
            .toList();
    return new PublicProfile(
        profile.getId(),
        approved.getFullName(),
        VerificationStatus.APPROVED,
        profile.getAvailability(),
        profilePhoto(approved).isPresent(),
        introduction(profile, approved),
        approved.getYearsOfExperience(),
        categories,
        areas.list(profile, null).stream().map(ServiceArea::name).toList(),
        portfolioItems(profile));
  }

  @Transactional(readOnly = true)
  public DocumentContent publicProfilePhoto(Long id) {
    var document =
        profilePhoto(published(id).getApprovedApplication())
            .orElseThrow(WorkerProfileManagementService::notFound);
    try {
      var safe = PhotoSanitizer.publicProfilePhoto(storage.read(document.getStorageKey()));
      return new DocumentContent(
          safe.content(), safe.kind().contentType(), safe.originalFilename());
    } catch (UncheckedIOException | IllegalArgumentException | ApiException ex) {
      throw notFound();
    }
  }

  @Transactional(readOnly = true)
  public DocumentContent publicPortfolioPhoto(Long id, Long itemId) {
    return portfolioPhoto(published(id), itemId);
  }

  private WorkerProfile published(Long id) {
    return profiles
        .findById(id)
        .filter(profile ->
            profile.getVerificationStatus() == VerificationStatus.APPROVED
                && profile.getApprovedApplication() != null
                && profile.getUser().getStatus() == AccountStatus.ACTIVE)
        .orElseThrow(WorkerProfileManagementService::notFound);
  }

  private WorkerProfile lockProfile(AuthenticatedUser principal) {
    WorkerProfile profile =
        profiles
            .findByUserIdForUpdate(principal.id())
            .orElseThrow(WorkerProfileManagementService::notFound);
    lockUser(principal);
    return profile;
  }

  private User lockUser(AuthenticatedUser principal) {
    return requireActive(users.findByIdForUpdate(principal.id()), principal);
  }

  private static User requireActive(Optional<User> account, AuthenticatedUser principal) {
    User user = account.orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    if (user.getRole() != Role.WORKER || user.getStatus() != AccountStatus.ACTIVE) {
      throw new ApiException(ErrorCode.FORBIDDEN);
    }
    if (user.getSessionVersion() != principal.sessionVersion()) {
      throw new ApiException(ErrorCode.INVALID_TOKEN);
    }
    return user;
  }

  private static String introduction(WorkerProfile profile, WorkerVerificationApplication base) {
    if (profile.getProfessionalIntroduction() != null) {
      return profile.getProfessionalIntroduction();
    }
    return base == null ? "" : base.getIntroduction();
  }

  private static List<CategorySummary> categories(WorkerVerificationApplication application) {
    return application == null
        ? List.of()
        : application.getCategories().stream()
            .sorted(
                Comparator.comparingInt(ServiceCategory::getDisplayOrder)
                    .thenComparing(ServiceCategory::getId))
            .map(CategorySummary::from)
            .toList();
  }

  private static Optional<WorkerVerificationDocument> profilePhoto(
      WorkerVerificationApplication application) {
    return application == null
        ? Optional.empty()
        : application.getDocuments().stream()
            .filter(document -> document.getDocumentType() == DocumentType.PROFILE_PHOTO)
            .findFirst();
  }

  private List<PortfolioItem> portfolioItems(WorkerProfile profile) {
    return portfolio.findByProfileIdOrderByIdDesc(profile.getId()).stream()
        .map(WorkerProfileManagementService::item)
        .toList();
  }

  private WorkerPortfolioItem findItem(WorkerProfile profile, Long itemId) {
    return portfolio
        .findByIdAndProfileId(itemId, profile.getId())
        .orElseThrow(WorkerProfileManagementService::notFound);
  }

  private DocumentContent portfolioPhoto(WorkerProfile profile, Long id) {
    WorkerPortfolioItem item = findItem(profile, id);
    try {
      return new DocumentContent(
          storage.read(item.getStorageKey()), FileKind.PNG.contentType(), "cong-viec.png");
    } catch (UncheckedIOException ex) {
      throw notFound();
    }
  }

  private static PortfolioItem item(WorkerPortfolioItem item) {
    return new PortfolioItem(item.getId(), item.getTitle(), item.getDescription());
  }

  private static ApiException notFound() {
    return new ApiException(ErrorCode.NOT_FOUND);
  }
}
