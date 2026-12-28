package com.homerepair.servicerequest.dto;

import com.homerepair.servicerequest.entity.AddressSnapshot;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.entity.ServiceRequestAttachment;
import com.homerepair.servicerequest.entity.ServiceRequestEvent;
import com.homerepair.servicerequest.enums.AttachmentMediaType;
import com.homerepair.servicerequest.enums.ScheduleType;
import com.homerepair.servicerequest.enums.ServiceRequestAction;
import com.homerepair.servicerequest.enums.ServiceRequestStatus;
import com.homerepair.servicerequest.service.RequestProgressLookup.Progress;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Response bodies of the customer service request API. */
public final class ServiceRequestResponses {

  private ServiceRequestResponses() {}

  public record Category(Long id, String name) {}

  public record Schedule(ScheduleType type, LocalDate preferredDate, LocalTime preferredTime) {
    public static Schedule of(ServiceRequest request) {
      return new Schedule(
          request.getScheduleType(), request.getPreferredDate(), request.getPreferredTime());
    }
  }

  /** Exact address and contact. Only ever returned to the request's owner. */
  public record Address(
      Long sourceAddressId,
      String contactName,
      String contactPhone,
      String provinceCode,
      String provinceName,
      String wardCode,
      String wardName,
      String streetAddress,
      String notes,
      Double latitude,
      Double longitude) {
    static Address of(AddressSnapshot snapshot) {
      return new Address(
          snapshot.getSourceAddressId(),
          snapshot.getContactName(),
          snapshot.getContactPhone(),
          snapshot.getProvinceCode(),
          snapshot.getProvinceName(),
          snapshot.getWardCode(),
          snapshot.getWardName(),
          snapshot.getStreetAddress(),
          snapshot.getNotes(),
          snapshot.getLatitude(),
          snapshot.getLongitude());
    }
  }

  public record Attachment(
      Long id,
      AttachmentMediaType mediaType,
      String contentType,
      String originalFilename,
      long sizeBytes) {
    static Attachment of(ServiceRequestAttachment attachment) {
      return new Attachment(
          attachment.getId(),
          attachment.getMediaType(),
          attachment.getContentType(),
          attachment.getOriginalFilename(),
          attachment.getSizeBytes());
    }
  }

  public record Event(
      Long id,
      ServiceRequestAction action,
      ServiceRequestStatus fromStatus,
      ServiceRequestStatus toStatus,
      String note,
      Instant createdAt) {
    static Event of(ServiceRequestEvent event) {
      return new Event(
          event.getId(),
          event.getAction(),
          event.getFromStatus(),
          event.getToStatus(),
          event.getNote(),
          event.getCreatedAt());
    }
  }

  public record Summary(
      Long id,
      String title,
      ServiceRequestStatus status,
      Category category,
      String provinceName,
      String wardName,
      Schedule schedule,
      Long estimatedBudget,
      int attachmentCount,
      int activeQuotationCount,
      Progress progress,
      Instant createdAt) {
    /** {@code progress} is the latest booking, or {@code null} before a worker was chosen. */
    public static Summary of(ServiceRequest request, Progress progress) {
      return new Summary(
          request.getId(),
          request.getTitle(),
          request.getStatus(),
          new Category(request.getCategory().getId(), request.getCategory().getName()),
          request.getAddress().getProvinceName(),
          request.getAddress().getWardName(),
          Schedule.of(request),
          request.getEstimatedBudget(),
          request.getAttachments().size(),
          request.getActiveQuotationCount(),
          request.getStatus() == ServiceRequestStatus.OPEN
                  || request.getStatus() == ServiceRequestStatus.EXPIRED
              ? null
              : progress,
          request.getCreatedAt());
    }
  }

  /**
   * Owner view. {@code editable} is false while quotations are active; {@code cancellable} is true
   * while the request is OPEN or its worker cancelled (booked requests are cancelled through the
   * booking); {@code reopenable} is true after the worker cancelled. Assignment fields are set
   * while a quotation is accepted.
   */
  public record Detail(
      Long id,
      String title,
      String description,
      ServiceRequestStatus status,
      boolean editable,
      boolean cancellable,
      boolean reopenable,
      Instant expiresAt,
      int activeQuotationCount,
      Long assignedWorkerProfileId,
      Long acceptedQuotationId,
      Instant assignedAt,
      Category category,
      Schedule schedule,
      Long estimatedBudget,
      Address address,
      List<Attachment> attachments,
      List<Event> events,
      String cancellationReason,
      Instant cancelledAt,
      Instant createdAt,
      Instant updatedAt) {
    public static Detail of(ServiceRequest request) {
      return new Detail(
          request.getId(),
          request.getTitle(),
          request.getDescription(),
          request.getStatus(),
          request.isEditable(),
          request.getStatus().isCancellableByCustomer(),
          request.getStatus() == ServiceRequestStatus.WORKER_CANCELLED
              || request.getStatus() == ServiceRequestStatus.EXPIRED,
          request.getStatus() == ServiceRequestStatus.OPEN ? request.deadline() : null,
          request.getActiveQuotationCount(),
          request.getAssignedWorker() == null ? null : request.getAssignedWorker().getId(),
          request.getAcceptedQuotationId(),
          request.getAssignedAt(),
          new Category(request.getCategory().getId(), request.getCategory().getName()),
          Schedule.of(request),
          request.getEstimatedBudget(),
          Address.of(request.getAddress()),
          request.getAttachments().stream().map(Attachment::of).toList(),
          request.getEvents().stream().map(Event::of).toList(),
          request.getCancellationReason(),
          request.getCancelledAt(),
          request.getCreatedAt(),
          request.getUpdatedAt());
    }
  }
}
