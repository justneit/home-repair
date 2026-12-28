package com.homerepair.servicerequest.service;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.response.PageResponse;
import com.homerepair.customer.repository.CustomerAddressRepository;
import com.homerepair.customer.service.CustomerAccountAccess;
import com.homerepair.notification.BusinessNotifications;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicecategory.entity.ServiceCategory;
import com.homerepair.servicecategory.repository.ServiceCategoryRepository;
import com.homerepair.servicerequest.dto.ServiceRequestForm;
import com.homerepair.servicerequest.dto.ServiceRequestResponses.Detail;
import com.homerepair.servicerequest.dto.ServiceRequestResponses.Summary;
import com.homerepair.servicerequest.entity.AddressSnapshot;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.entity.ServiceRequestAttachment;
import com.homerepair.servicerequest.enums.ScheduleType;
import com.homerepair.servicerequest.enums.ServiceRequestStatus;
import com.homerepair.servicerequest.event.ServiceRequestCancelled;
import com.homerepair.servicerequest.event.ServiceRequestReopened;
import com.homerepair.servicerequest.repository.ServiceRequestRepository;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Customer side of service requests. The owner is always derived from the access token; requests of
 * other customers behave as if they did not exist (404).
 */
@Service
public class ServiceRequestService {

  /** Schedules are entered and shown in Vietnam time. */
  public static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

  static final int MAX_SCHEDULE_DAYS = 60;
  static final int MAX_PAGE_SIZE = 50;

  /** A newly published request, or the one already published from the same draft. */
  public record Publication(Detail request, boolean created) {}

  /** A private attachment file. */
  public record AttachmentContent(byte[] content, String contentType, String filename) {}

  private final BusinessNotifications notifications;
  private final CustomerAccountAccess accounts;
  private final ServiceRequestRepository requests;
  private final ServiceCategoryRepository categories;
  private final CustomerAddressRepository addresses;
  private final ServiceRequestAttachments attachments;
  private final ApplicationEventPublisher events;
  private final RequestProgressLookup progressLookup;
  private final Clock clock;

  public ServiceRequestService(
      BusinessNotifications notifications,
      CustomerAccountAccess accounts,
      ServiceRequestRepository requests,
      ServiceCategoryRepository categories,
      CustomerAddressRepository addresses,
      ServiceRequestAttachments attachments,
      ApplicationEventPublisher events,
      RequestProgressLookup progressLookup,
      Clock clock) {
    this.notifications = notifications;
    this.accounts = accounts;
    this.requests = requests;
    this.categories = categories;
    this.addresses = addresses;
    this.attachments = attachments;
    this.events = events;
    this.progressLookup = progressLookup;
    this.clock = clock;
  }

  /** Own requests, newest first. An empty {@code statuses} list means any status. */
  @Transactional(readOnly = true)
  public PageResponse<Summary> list(
      AuthenticatedUser principal,
      List<ServiceRequestStatus> statuses,
      String query,
      int page,
      int size) {
    var owner = accounts.read(principal);
    var pageable =
        PageRequest.of(
            Math.max(page, 0),
            Math.clamp(size, 1, MAX_PAGE_SIZE),
            Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
    boolean any = statuses == null || statuses.isEmpty();
    var result =
        requests.search(
            owner.getId(),
            any,
            !any && statuses.contains(ServiceRequestStatus.AWAITING_PAYMENT),
            any ? List.of(ServiceRequestStatus.OPEN) : statuses,
            likePattern(query),
            pageable);
    Map<Long, RequestProgressLookup.Progress> progress =
        result.isEmpty()
            ? Map.of()
            : progressLookup.latestFor(
                result.getContent().stream().map(ServiceRequest::getId).toList());
    return PageResponse.from(result, request -> Summary.of(request, progress.get(request.getId())));
  }

  @Transactional(readOnly = true)
  public Detail get(AuthenticatedUser principal, Long id) {
    var owner = accounts.read(principal);
    return Detail.of(owned(id, owner.getId()));
  }

  @Transactional
  public Publication create(
      AuthenticatedUser principal, ServiceRequestForm form, List<MultipartFile> files) {
    // Locking the customer serializes submissions, so one draft can only be published once.
    var owner = accounts.lock(principal);
    if (form.clientRequestId() == null) {
      throw invalid(Map.of("clientRequestId", "Thiếu mã yêu cầu."));
    }
    String clientRequestId = form.clientRequestId().toLowerCase();
    var existing = requests.findByCustomerIdAndClientRequestId(owner.getId(), clientRequestId);
    if (existing.isPresent()) {
      return new Publication(Detail.of(existing.get()), false);
    }

    Map<String, String> errors = new LinkedHashMap<>();
    var content = content(form, null, errors);
    AddressSnapshot address = null;
    if (form.addressId() == null) {
      errors.putIfAbsent("addressId", "Vui lòng chọn địa chỉ.");
    } else {
      address = snapshot(form.addressId(), owner.getId(), errors);
    }
    var uploads = attachments.validate(files, List.of(), errors);
    if (!errors.isEmpty()) {
      throw invalid(errors);
    }

    Instant now = now();
    checkDuplicate(
        owner.getId(),
        null,
        content.category().getId(),
        address,
        content.title(),
        content.description(),
        now);
    var request = ServiceRequest.publish(owner, clientRequestId, content, address, now);
    attachments.store(request, uploads, now);
    requests.saveAndFlush(request);
    notifications.matchingRequest(request, now, "published");
    return new Publication(Detail.of(request), true);
  }

  @Transactional
  public Detail update(
      AuthenticatedUser principal, Long id, ServiceRequestForm form, List<MultipartFile> files) {
    var owner = accounts.lock(principal);
    var request =
        requests
            .findByIdAndCustomerIdForUpdate(id, owner.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    request.requireEditable();

    Map<String, String> errors = new LinkedHashMap<>();
    var content = content(form, request.getCategory(), errors);
    var address =
        form.addressId() == null ? null : snapshot(form.addressId(), owner.getId(), errors);
    var removed = removed(request, form.removedAttachmentIds(), errors);
    var kept =
        request.getAttachments().stream()
            .filter(attachment -> !removed.contains(attachment))
            .toList();
    var uploads = attachments.validate(files, kept, errors);
    if (!errors.isEmpty()) {
      throw invalid(errors);
    }

    Instant now = now();
    request.requireLive(now);
    checkDuplicate(
        owner.getId(),
        id,
        content.category().getId(),
        address == null ? request.getAddress() : address,
        content.title(),
        content.description(),
        now);
    removed.forEach(attachment -> attachments.delete(request, attachment));
    attachments.store(request, uploads, now);
    request.edit(content, address, owner, now);
    requests.flush(); // assigns ids to the new history entry and attachments
    return Detail.of(request);
  }

  @Transactional
  public Detail cancel(AuthenticatedUser principal, Long id, String reason) {
    var owner = accounts.lock(principal);
    var request =
        requests
            .findByIdAndCustomerIdForUpdate(id, owner.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    Instant now = now();
    request.cancel(reason.strip(), owner, now);
    // Closes the request's active quotations in this transaction (see ServiceRequestCancelled).
    events.publishEvent(new ServiceRequestCancelled(request, owner, now));
    requests.flush(); // assigns ids to the new history entry and attachments
    return Detail.of(request);
  }

  /**
   * Publishes the request again after its worker cancelled before starting; the previously accepted
   * quotation is closed and new quotations can be received.
   */
  @Transactional
  public Detail reopen(AuthenticatedUser principal, Long id, LocalDateTime preferredAt) {
    var owner = accounts.lock(principal);
    var request =
        requests
            .findByIdAndCustomerIdForUpdate(id, owner.getId())
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    Long previousQuotationId = request.getAcceptedQuotationId();
    Instant now = now();
    var local = LocalDateTime.now(clock.withZone(VIETNAM));
    if (preferredAt != null
        && (preferredAt.isBefore(local.plusMinutes(30))
            || preferredAt.toLocalDate().isAfter(local.toLocalDate().plusDays(MAX_SCHEDULE_DAYS))))
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of(
              "preferredAt",
              "Vui lòng chọn giờ hẹn trước ít nhất 30 phút và trong vòng "
                  + MAX_SCHEDULE_DAYS
                  + " ngày tới."));
    checkDuplicate(
        owner.getId(),
        id,
        request.getCategory().getId(),
        request.getAddress(),
        request.getTitle(),
        request.getDescription(),
        now);
    request.reopen(owner, now, preferredAt);
    events.publishEvent(new ServiceRequestReopened(request, previousQuotationId, owner, now));
    notifications.matchingRequest(request, now, "reopened:" + now.toEpochMilli());
    requests.flush();
    return Detail.of(request);
  }

  @Transactional(readOnly = true)
  public AttachmentContent attachment(AuthenticatedUser principal, Long id, Long attachmentId) {
    var owner = accounts.read(principal);
    var attachment =
        owned(id, owner.getId()).getAttachments().stream()
            .filter(candidate -> candidate.getId().equals(attachmentId))
            .findFirst()
            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
    return new AttachmentContent(
        attachments.read(attachment),
        attachment.getContentType(),
        attachment.getOriginalFilename());
  }

  // The customer lock serializes submissions from different drafts and devices.
  private void checkDuplicate(
      Long customer,
      Long exclude,
      Long category,
      AddressSnapshot address,
      String title,
      String description,
      Instant now) {
    var active =
        List.of(
            ServiceRequestStatus.OPEN,
            ServiceRequestStatus.ASSIGNED,
            ServiceRequestStatus.IN_PROGRESS);
    for (var item : requests.findByCustomerIdAndCategoryIdAndStatusIn(customer, category, active)) {
      if (item.getId().equals(exclude) || item.due(now)) continue;
      var other = item.getAddress();
      if (address.getProvinceCode().equals(other.getProvinceCode())
          && address.getWardCode().equals(other.getWardCode())
          && canonical(address.getStreetAddress()).equals(canonical(other.getStreetAddress()))
          && canonical(title).equals(canonical(item.getTitle()))
          && canonical(description).equals(canonical(item.getDescription()))) {
        throw new ApiException(
            ErrorCode.SERVICE_REQUEST_DUPLICATE,
            Map.of("existingRequestId", item.getId().toString()));
      }
    }
  }

  private static String canonical(String text) {
    return Normalizer.normalize(text, Normalizer.Form.NFC)
        .toLowerCase(Locale.ROOT)
        .strip()
        .replaceAll("(?U)\\s+", " ")
        .replaceFirst("[.!?]+$", "");
  }

  private ServiceRequest owned(Long id, Long customerId) {
    return requests
        .findByIdAndCustomerId(id, customerId)
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  /**
   * Validates everything except the address. An inactive category is only accepted if the request
   * already uses it ({@code current}), so old requests stay editable.
   */
  private ServiceRequest.Content content(
      ServiceRequestForm form, ServiceCategory current, Map<String, String> errors) {
    ServiceCategory category =
        categories
            .findById(form.categoryId())
            .filter(found ->
                found.isActive() || (current != null && found.getId().equals(current.getId())))
            .orElse(null);
    if (category == null) {
      errors.putIfAbsent("categoryId", "Loại dịch vụ không tồn tại hoặc đã ngừng hoạt động.");
    }

    LocalDateTime local = LocalDateTime.now(clock.withZone(VIETNAM));
    LocalDate date = null;
    LocalTime time = null;
    if (form.scheduleType() == ScheduleType.TODAY) {
      date = local.toLocalDate();
    } else if (form.scheduleType() == ScheduleType.SPECIFIC) {
      if (form.preferredDate() == null || form.preferredTime() == null) {
        errors.putIfAbsent("preferredDate", "Vui lòng chọn ngày và giờ mong muốn.");
      } else {
        date = form.preferredDate();
        time = form.preferredTime().truncatedTo(ChronoUnit.MINUTES);
        if (!LocalDateTime.of(date, time).isAfter(local)) {
          errors.putIfAbsent("preferredDate", "Thời gian mong muốn phải sau thời điểm hiện tại.");
        } else if (date.isAfter(local.toLocalDate().plusDays(MAX_SCHEDULE_DAYS))) {
          errors.putIfAbsent(
              "preferredDate", "Chỉ có thể hẹn trong vòng " + MAX_SCHEDULE_DAYS + " ngày tới.");
        }
      }
    }

    return new ServiceRequest.Content(
        category,
        normalizeSpaces(form.title()),
        form.description().strip(),
        form.scheduleType(),
        date,
        time,
        form.estimatedBudget());
  }

  private AddressSnapshot snapshot(Long addressId, Long customerId, Map<String, String> errors) {
    var address = addresses.findByIdAndOwnerId(addressId, customerId);
    if (address.isEmpty()) {
      errors.putIfAbsent("addressId", "Địa chỉ không tồn tại trong sổ địa chỉ của bạn.");
      return null;
    }
    return AddressSnapshot.of(address.get());
  }

  private static List<ServiceRequestAttachment> removed(
      ServiceRequest request, List<Long> ids, Map<String, String> errors) {
    if (ids == null || ids.isEmpty()) {
      return List.of();
    }
    var wanted = new HashSet<>(ids);
    var found =
        request.getAttachments().stream()
            .filter(attachment -> wanted.contains(attachment.getId()))
            .toList();
    if (found.size() != wanted.size() || wanted.stream().anyMatch(Objects::isNull)) {
      errors.putIfAbsent("removedAttachmentIds", "Tệp đính kèm không thuộc yêu cầu này.");
    }
    return found;
  }

  private Instant now() {
    return clock.instant().truncatedTo(ChronoUnit.MICROS);
  }

  private static String normalizeSpaces(String value) {
    return value.strip().replaceAll("\\s+", " ");
  }

  private static String likePattern(String query) {
    if (query == null || query.isBlank()) {
      return null;
    }
    String trimmed = normalizeSpaces(query);
    if (trimmed.length() > 100) {
      trimmed = trimmed.substring(0, 100);
    }
    return "%" + trimmed.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }

  private static ApiException invalid(Map<String, String> errors) {
    return new ApiException(ErrorCode.VALIDATION_ERROR, errors);
  }
}
