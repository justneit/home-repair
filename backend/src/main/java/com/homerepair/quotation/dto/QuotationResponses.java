package com.homerepair.quotation.dto;

import com.homerepair.matching.MatchingModel.Match;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.quotation.entity.QuotationEvent;
import com.homerepair.quotation.enums.QuotationAction;
import com.homerepair.quotation.enums.QuotationClosedReason;
import com.homerepair.quotation.enums.QuotationStatus;
import com.homerepair.quotation.service.WorkerEligibility.Issue;
import com.homerepair.quotation.service.WorkerEligibility.Worker;
import com.homerepair.servicerequest.dto.ServiceRequestResponses.Category;
import com.homerepair.servicerequest.dto.ServiceRequestResponses.Schedule;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.enums.ServiceRequestStatus;
import com.homerepair.worker.entity.WorkerProfile;
import com.homerepair.worker.enums.DocumentType;
import com.homerepair.worker.enums.WorkerAvailability;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Response bodies of the quotation APIs. Customer views never contain commission data. */
public final class QuotationResponses {

  private QuotationResponses() {}

  /** Estimated prices. {@code inspectionFee} applies only if the customer declines the repair. */
  public record Price(long laborCost, long materialCost, Long inspectionFee, long estimatedTotal) {
    static Price of(Quotation quotation) {
      return new Price(
          quotation.getLaborCost(),
          quotation.getMaterialCost(),
          quotation.getInspectionFee(),
          quotation.getEstimatedTotal());
    }

    static Price of(QuotationEvent event) {
      return new Price(
          event.getLaborCost(),
          event.getMaterialCost(),
          event.getInspectionFee(),
          event.getEstimatedTotal());
    }
  }

  /** Worker-only estimate of the platform commission (labor only); nothing is collected. */
  public record Commission(BigDecimal rate, long commissionAmount, long workerProceeds) {
    static Commission of(Quotation quotation) {
      return new Commission(
          BigDecimal.valueOf(quotation.getCommissionRateBps(), 4),
          quotation.getCommissionAmount(),
          quotation.getWorkerProceeds());
    }
  }

  /** Proposed visit in Vietnam local time. */
  public record Appointment(LocalDate date, LocalTime time, int durationMinutes) {
    static Appointment of(Quotation quotation) {
      return new Appointment(
          quotation.getAppointmentDate(),
          quotation.getAppointmentTime(),
          quotation.getDurationMinutes());
    }

    static Appointment of(QuotationEvent event) {
      return new Appointment(
          event.getAppointmentDate(), event.getAppointmentTime(), event.getDurationMinutes());
    }
  }

  /** Approximate request data a worker may see: no customer identity or exact address. */
  public record RequestInfo(
      Long id,
      String title,
      ServiceRequestStatus status,
      Category category,
      String provinceName,
      String wardName,
      Schedule schedule,
      Long estimatedBudget) {
    public static RequestInfo of(ServiceRequest request) {
      return new RequestInfo(
          request.getId(),
          request.getTitle(),
          request.getStatus(),
          new Category(request.getCategory().getId(), request.getCategory().getName()),
          request.getAddress().getProvinceName(),
          request.getAddress().getWardName(),
          Schedule.of(request),
          request.getEstimatedBudget());
    }
  }

  /** Exact address and contact; only for the worker whose quotation was accepted. */
  public record CustomerContact(
      String contactName,
      String contactPhone,
      String streetAddress,
      String wardName,
      String provinceName,
      String notes) {
    public static CustomerContact of(ServiceRequest request) {
      var address = request.getAddress();
      return new CustomerContact(
          address.getContactName(),
          address.getContactPhone(),
          address.getStreetAddress(),
          address.getWardName(),
          address.getProvinceName(),
          address.getNotes());
    }
  }

  public record Event(
      Long id,
      QuotationAction action,
      QuotationStatus fromStatus,
      QuotationStatus toStatus,
      int revision,
      Price price,
      Appointment appointment,
      String note,
      Instant createdAt) {
    static Event of(QuotationEvent event) {
      return new Event(
          event.getId(),
          event.getAction(),
          event.getFromStatus(),
          event.getToStatus(),
          event.getRevision(),
          Price.of(event),
          Appointment.of(event),
          event.getNote(),
          event.getCreatedAt());
    }
  }

  public record WorkerSummary(
      Long id,
      QuotationStatus status,
      QuotationClosedReason closedReason,
      int revision,
      Price price,
      Commission commission,
      Appointment appointment,
      RequestInfo request,
      Instant submittedAt,
      Instant updatedAt) {
    public static WorkerSummary of(Quotation quotation) {
      return new WorkerSummary(
          quotation.getId(),
          quotation.getStatus(),
          quotation.getClosedReason(),
          quotation.getRevision(),
          Price.of(quotation),
          Commission.of(quotation),
          Appointment.of(quotation),
          RequestInfo.of(quotation.getRequest()),
          quotation.getSubmittedAt(),
          quotation.getUpdatedAt());
    }
  }

  /**
   * The worker's view of their quotation. {@code customerContact} is only set once this quotation
   * was accepted.
   */
  public record WorkerDetail(
      Long id,
      QuotationStatus status,
      QuotationClosedReason closedReason,
      int revision,
      boolean editable,
      Price price,
      Commission commission,
      Appointment appointment,
      String approach,
      String notes,
      String withdrawalReason,
      RequestInfo request,
      CustomerContact customerContact,
      List<Event> events,
      Instant submittedAt,
      Instant updatedAt,
      Instant withdrawnAt,
      Instant acceptedAt,
      Instant closedAt) {
    public static WorkerDetail of(Quotation quotation) {
      ServiceRequest request = quotation.getRequest();
      boolean accepted =
          quotation.getStatus() == QuotationStatus.ACCEPTED
              && request.isAssignedTo(quotation.getWorker().getId());
      return new WorkerDetail(
          quotation.getId(),
          quotation.getStatus(),
          quotation.getClosedReason(),
          quotation.getRevision(),
          quotation.isActive() && request.getStatus().isOpenForQuotations(),
          Price.of(quotation),
          Commission.of(quotation),
          Appointment.of(quotation),
          quotation.getApproach(),
          quotation.getNotes(),
          quotation.getWithdrawalReason(),
          RequestInfo.of(request),
          accepted ? CustomerContact.of(request) : null,
          quotation.getEvents().stream().map(Event::of).toList(),
          quotation.getSubmittedAt(),
          quotation.getUpdatedAt(),
          quotation.getWithdrawnAt(),
          quotation.getAcceptedAt(),
          quotation.getClosedAt());
    }
  }

  /**
   * Public worker data shown with a quotation. Ratings and service-specific experience accompany
   * the match. {@code publicProfile} tells whether {@code /api/v1/workers/{profileId}} is
   * available.
   */
  public record WorkerInfo(
      Long profileId,
      String displayName,
      Integer yearsOfExperience,
      boolean verified,
      boolean publicProfile,
      boolean hasProfilePhoto,
      WorkerAvailability availability) {

    /** Real profile data only; the name and experience come from the effective approval. */
    public static WorkerInfo of(Worker worker) {
      WorkerProfile profile = worker.profile();
      var application =
          profile.getApprovedApplication() != null
              ? profile.getApprovedApplication()
              : profile.getCurrentApplication();
      boolean published = worker.approved() && worker.active();
      boolean photo =
          published
              && profile.getApprovedApplication().getDocuments().stream()
                  .anyMatch(document -> document.getDocumentType() == DocumentType.PROFILE_PHOTO);
      return new WorkerInfo(
          profile.getId(),
          application != null ? application.getFullName() : worker.user().getFullName(),
          application != null ? application.getYearsOfExperience() : null,
          worker.approved(),
          published,
          photo,
          profile.getAvailability());
    }
  }

  /**
   * A quotation as the customer sees it. {@code acceptable} is false when the quotation is not
   * active, the request is no longer open, or the worker currently cannot take the job ({@code
   * unavailableReason}).
   */
  public record CustomerView(
      Long id,
      QuotationStatus status,
      QuotationClosedReason closedReason,
      int revision,
      Price price,
      Appointment appointment,
      String approach,
      String notes,
      WorkerInfo worker,
      boolean acceptable,
      Issue unavailableReason,
      Match match,
      boolean recommended,
      Instant submittedAt,
      Instant updatedAt,
      Instant acceptedAt) {
    public static CustomerView of(
        Quotation quotation,
        WorkerInfo worker,
        boolean acceptable,
        Issue unavailableReason,
        Match match,
        boolean recommended) {
      return new CustomerView(
          quotation.getId(),
          quotation.getStatus(),
          quotation.getClosedReason(),
          quotation.getRevision(),
          Price.of(quotation),
          Appointment.of(quotation),
          quotation.getApproach(),
          quotation.getNotes(),
          worker,
          acceptable,
          unavailableReason,
          match,
          recommended,
          quotation.getSubmittedAt(),
          quotation.getUpdatedAt(),
          quotation.getAcceptedAt());
    }
  }

  /** Commission settings for the worker's price preview. */
  public record PricingPolicy(BigDecimal commissionRate, String commissionBase) {}
}
