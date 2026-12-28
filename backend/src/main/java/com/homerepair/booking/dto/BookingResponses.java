package com.homerepair.booking.dto;

import com.homerepair.booking.entity.Booking;
import com.homerepair.booking.entity.BookingAdjustment;
import com.homerepair.booking.entity.BookingEvent;
import com.homerepair.booking.entity.BookingReschedule;
import com.homerepair.booking.entity.CompletionPhoto;
import com.homerepair.booking.entity.CompletionReport;
import com.homerepair.booking.enums.ActorRole;
import com.homerepair.booking.enums.AdjustmentStatus;
import com.homerepair.booking.enums.BookingAction;
import com.homerepair.booking.enums.BookingOperation;
import com.homerepair.booking.enums.BookingStatus;
import com.homerepair.booking.enums.ClosureReason;
import com.homerepair.booking.enums.PaymentStatus;
import com.homerepair.booking.enums.PhotoPhase;
import com.homerepair.booking.enums.ReportStatus;
import com.homerepair.booking.enums.RescheduleStatus;
import com.homerepair.quotation.dto.QuotationResponses.CustomerContact;
import com.homerepair.quotation.dto.QuotationResponses.WorkerInfo;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.servicerequest.dto.ServiceRequestResponses.Category;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.enums.AttachmentMediaType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

/**
 * Response bodies of the booking APIs. Customer views never contain commission data; worker views
 * contain the customer's exact address and contact only while the booking was not cancelled.
 */
public final class BookingResponses {

  private BookingResponses() {}

  /** The confirmed appointment in Vietnam local time, plus the UTC instants. */
  public record Appointment(
      LocalDate date, LocalTime time, int durationMinutes, Instant startsAt, Instant endsAt) {
    static Appointment of(Booking booking) {
      return new Appointment(
          booking.getAppointmentDate(),
          booking.getAppointmentTime(),
          booking.getDurationMinutes(),
          booking.getStartsAt(),
          booking.getEndsAt());
    }
  }

  /**
   * The currently approved price. {@code inspectionFee} (if agreed) applies only when the customer
   * declines after the inspection. {@code version} 1 is the accepted quotation.
   */
  public record Price(
      long laborCost, long materialCost, Long inspectionFee, long total, int version) {
    static Price of(Booking booking) {
      return new Price(
          booking.getLaborCost(),
          booking.getMaterialCost(),
          booking.getInspectionFee(),
          booking.getAgreedTotal(),
          booking.getPriceVersion());
    }
  }

  /** The accepted quotation the booking started from (never changed). */
  public record OriginalQuotation(
      Long id,
      int revision,
      long laborCost,
      long materialCost,
      Long inspectionFee,
      long total,
      String approach,
      String notes,
      Instant acceptedAt) {
    static OriginalQuotation of(Quotation quotation) {
      return new OriginalQuotation(
          quotation.getId(),
          quotation.getRevision(),
          quotation.getLaborCost(),
          quotation.getMaterialCost(),
          quotation.getInspectionFee(),
          quotation.getEstimatedTotal(),
          quotation.getApproach(),
          quotation.getNotes(),
          quotation.getAcceptedAt());
    }
  }

  /** Worker-only estimate on the approved labor cost with the preserved rate. */
  public record Earnings(BigDecimal commissionRate, long commissionAmount, long workerProceeds) {
    static Earnings of(Booking booking) {
      long commission = booking.estimatedCommission();
      return new Earnings(rate(booking), commission, booking.getAgreedTotal() - commission);
    }
  }

  /**
   * Final amounts fixed when the customer confirmed the repair (or the inspection fee after a
   * termination). Prepared for the payment module; nothing has been collected. Commission fields
   * are {@code null} in customer views.
   */
  public record Settlement(
      long laborCost,
      long materialCost,
      Long inspectionFeeCharged,
      long total,
      long payableAmount,
      PaymentStatus paymentStatus,
      BigDecimal commissionRate,
      Long commissionAmount,
      Long workerProceeds) {
    static Settlement of(Booking booking, boolean withCommission) {
      if (booking.getFinalTotal() == null) {
        return null;
      }
      return new Settlement(
          booking.getFinalLaborCost(),
          booking.getFinalMaterialCost(),
          booking.getInspectionFeeCharged(),
          booking.getFinalTotal(),
          booking.getPayableAmount(),
          booking.getPaymentStatus(),
          withCommission ? rate(booking) : null,
          withCommission ? booking.getCommissionAmount() : null,
          withCommission ? booking.getWorkerProceeds() : null);
    }
  }

  public record Adjustment(
      Long id,
      int proposalNumber,
      boolean hasEvidence,
      AdjustmentStatus status,
      long previousLaborCost,
      long previousMaterialCost,
      long previousTotal,
      long laborCost,
      long materialCost,
      long total,
      String reason,
      Instant proposedAt,
      Instant decidedAt,
      String decisionNote) {
    static Adjustment of(BookingAdjustment adjustment) {
      return new Adjustment(
          adjustment.getId(),
          adjustment.getProposalNumber(),
          adjustment.getEvidenceKey() != null,
          adjustment.getStatus(),
          adjustment.getPreviousLaborCost(),
          adjustment.getPreviousMaterialCost(),
          adjustment.getPreviousTotal(),
          adjustment.getLaborCost(),
          adjustment.getMaterialCost(),
          adjustment.getTotal(),
          adjustment.getReason(),
          adjustment.getProposedAt(),
          adjustment.getDecidedAt(),
          adjustment.getDecisionNote());
    }
  }

  public record Reschedule(
      Long id,
      RescheduleStatus status,
      ActorRole proposedBy,
      LocalDate previousDate,
      LocalTime previousTime,
      LocalDate proposedDate,
      LocalTime proposedTime,
      int durationMinutes,
      String reason,
      Instant createdAt,
      Instant respondedAt,
      String responseNote) {
    static Reschedule of(BookingReschedule reschedule) {
      return new Reschedule(
          reschedule.getId(),
          reschedule.getStatus(),
          reschedule.getProposedByRole(),
          reschedule.getPreviousDate(),
          reschedule.getPreviousTime(),
          reschedule.getProposedDate(),
          reschedule.getProposedTime(),
          reschedule.getDurationMinutes(),
          reschedule.getReason(),
          reschedule.getCreatedAt(),
          reschedule.getRespondedAt(),
          reschedule.getResponseNote());
    }
  }

  public record Photo(Long id, PhotoPhase phase, String contentType) {
    static Photo of(CompletionPhoto photo) {
      return new Photo(photo.getId(), photo.getPhase(), photo.getContentType());
    }
  }

  public record Report(
      Long id,
      ReportStatus status,
      String workSummary,
      String notes,
      String warrantyInfo,
      long laborCost,
      long materialCost,
      long total,
      List<Photo> photos,
      Instant submittedAt,
      Instant reviewedAt,
      String customerFeedback) {
    static Report of(CompletionReport report) {
      return new Report(
          report.getId(),
          report.getStatus(),
          report.getWorkSummary(),
          report.getNotes(),
          report.getWarrantyInfo(),
          report.getLaborCost(),
          report.getMaterialCost(),
          report.getTotal(),
          report.getPhotos().stream().map(Photo::of).toList(),
          report.getSubmittedAt(),
          report.getReviewedAt(),
          report.getCustomerFeedback());
    }
  }

  public record Event(
      Long id,
      BookingAction action,
      BookingStatus fromStatus,
      BookingStatus toStatus,
      String note,
      ActorRole actorRole,
      Instant createdAt) {
    static Event of(BookingEvent event) {
      return new Event(
          event.getId(),
          event.getAction(),
          event.getFromStatus(),
          event.getToStatus(),
          event.getNote(),
          event.getActorRole(),
          event.getCreatedAt());
    }
  }

  /** When each step happened; {@code null} for steps not reached. */
  public record Milestones(
      Instant confirmedAt,
      Instant departedAt,
      Instant arrivedAt,
      Instant startedAt,
      Instant completionSubmittedAt,
      Instant customerConfirmedAt,
      Instant closedAt) {
    static Milestones of(Booking booking) {
      return new Milestones(
          booking.getConfirmedAt(),
          booking.getDepartedAt(),
          booking.getArrivedAt(),
          booking.getStartedAt(),
          booking.getCompletionSubmittedAt(),
          booking.getCustomerConfirmedAt(),
          booking.getClosedAt());
    }
  }

  /** Why and by whom a booking ended early. */
  public record Closure(ClosureReason reason, String note, ActorRole closedBy, Instant closedAt) {
    static Closure of(Booking booking) {
      return booking.getClosureReason() == null
          ? null
          : new Closure(
              booking.getClosureReason(),
              booking.getClosureNote(),
              booking.getClosedByRole(),
              booking.getClosedAt());
    }
  }

  /** The assigned worker as the customer sees them, including the phone number for this job. */
  public record WorkerContact(WorkerInfo profile, String phoneNumber) {}

  public record Destination(double latitude, double longitude) {
    static Destination of(Booking booking) {
      var address = booking.getAddress();
      return address.getLatitude() == null || address.getLongitude() == null
          ? null
          : new Destination(address.getLatitude(), address.getLongitude());
    }
  }

  /** The customer's view of a booking. */
  public record CustomerView(
      Long id,
      String arrivalCode,
      Instant codeExpiresAt,
      Long requestId,
      BookingStatus status,
      Appointment appointment,
      Price price,
      OriginalQuotation quotation,
      Settlement settlement,
      PaymentStatus paymentStatus,
      WorkerContact worker,
      Destination destination,
      Closure closure,
      Milestones milestones,
      List<Adjustment> adjustments,
      List<Reschedule> reschedules,
      List<Report> reports,
      List<Event> events,
      Set<BookingOperation> actions,
      Instant updatedAt) {
    public static CustomerView of(
        Booking booking, WorkerContact worker, Set<BookingOperation> actions) {
      return new CustomerView(
          booking.getId(),
          booking.getArrivalCode(),
          booking.getCodeExpiresAt(),
          booking.getRequest().getId(),
          booking.getStatus(),
          Appointment.of(booking),
          Price.of(booking),
          OriginalQuotation.of(booking.getQuotation()),
          Settlement.of(booking, false),
          booking.getPaymentStatus(),
          worker,
          Destination.of(booking),
          Closure.of(booking),
          Milestones.of(booking),
          booking.getAdjustments().stream().map(Adjustment::of).toList(),
          booking.getReschedules().stream().map(Reschedule::of).toList(),
          booking.getReports().stream().map(Report::of).toList(),
          booking.getEvents().stream().map(Event::of).toList(),
          actions,
          booking.getUpdatedAt());
    }
  }

  /** A request attachment the assigned worker may load from the job attachment endpoint. */
  public record RequestAttachment(Long id, AttachmentMediaType mediaType, String contentType) {}

  /** The request as the assigned worker sees it. */
  public record RequestInfo(
      Long id,
      String title,
      String description,
      Category category,
      List<RequestAttachment> attachments) {
    static RequestInfo of(ServiceRequest request) {
      return new RequestInfo(
          request.getId(),
          request.getTitle(),
          request.getDescription(),
          new Category(request.getCategory().getId(), request.getCategory().getName()),
          request.getAttachments().stream()
              .map(attachment ->
                  new RequestAttachment(
                      attachment.getId(), attachment.getMediaType(), attachment.getContentType()))
              .toList());
    }
  }

  /** The assigned worker's view of a booking. */
  public record WorkerView(
      Long id,
      Instant codeExpiresAt,
      BookingStatus status,
      Appointment appointment,
      Price price,
      Earnings earnings,
      OriginalQuotation quotation,
      Settlement settlement,
      PaymentStatus paymentStatus,
      RequestInfo request,
      String provinceName,
      String wardName,
      CustomerContact customerContact,
      Destination destination,
      Closure closure,
      Milestones milestones,
      List<Adjustment> adjustments,
      List<Reschedule> reschedules,
      List<Report> reports,
      List<Event> events,
      Set<BookingOperation> actions,
      Instant updatedAt) {
    public static WorkerView of(Booking booking, Set<BookingOperation> actions) {
      return new WorkerView(
          booking.getId(),
          booking.getCodeExpiresAt(),
          booking.getStatus(),
          Appointment.of(booking),
          Price.of(booking),
          Earnings.of(booking),
          OriginalQuotation.of(booking.getQuotation()),
          Settlement.of(booking, true),
          booking.getPaymentStatus(),
          RequestInfo.of(booking.getRequest()),
          booking.getAddress().getProvinceName(),
          booking.getAddress().getWardName(),
          contact(booking),
          booking.getStatus() == BookingStatus.CANCELLED ? null : Destination.of(booking),
          Closure.of(booking),
          Milestones.of(booking),
          booking.getAdjustments().stream().map(Adjustment::of).toList(),
          booking.getReschedules().stream().map(Reschedule::of).toList(),
          booking.getReports().stream().map(Report::of).toList(),
          booking.getEvents().stream().map(Event::of).toList(),
          actions,
          booking.getUpdatedAt());
    }
  }

  /** A row of the worker's schedule. */
  public record WorkerSummary(
      Long id,
      Long requestId,
      String title,
      Category category,
      BookingStatus status,
      Appointment appointment,
      String provinceName,
      String wardName,
      String streetAddress,
      String contactName,
      long total,
      long estimatedProceeds,
      boolean adjustmentPending,
      boolean reschedulePending,
      ClosureReason closureReason) {
    public static WorkerSummary of(Booking booking) {
      ServiceRequest request = booking.getRequest();
      boolean cancelled = booking.getStatus() == BookingStatus.CANCELLED;
      return new WorkerSummary(
          booking.getId(),
          request.getId(),
          request.getTitle(),
          new Category(request.getCategory().getId(), request.getCategory().getName()),
          booking.getStatus(),
          Appointment.of(booking),
          booking.getAddress().getProvinceName(),
          booking.getAddress().getWardName(),
          cancelled ? null : booking.getAddress().getStreetAddress(),
          cancelled ? null : booking.getAddress().getContactName(),
          booking.getAgreedTotal(),
          booking.getAgreedTotal() - booking.estimatedCommission(),
          booking.pendingAdjustment().isPresent(),
          booking.pendingReschedule().isPresent(),
          booking.getClosureReason());
    }
  }

  /** Number of the worker's bookings per tab, for the schedule header. */
  public record WorkerOverview(long upcoming, long active, long history, long today) {}

  private static CustomerContact contact(Booking booking) {
    if (booking.getStatus() == BookingStatus.CANCELLED) {
      return null;
    }
    var address = booking.getAddress();
    return new CustomerContact(
        address.getContactName(),
        address.getContactPhone(),
        address.getStreetAddress(),
        address.getWardName(),
        address.getProvinceName(),
        address.getNotes());
  }

  private static BigDecimal rate(Booking booking) {
    return BigDecimal.valueOf(booking.getCommissionRateBps(), 4);
  }
}
