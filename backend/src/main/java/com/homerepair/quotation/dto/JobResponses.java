package com.homerepair.quotation.dto;

import com.homerepair.quotation.dto.QuotationResponses.CustomerContact;
import com.homerepair.quotation.entity.Quotation;
import com.homerepair.quotation.enums.QuotationStatus;
import com.homerepair.quotation.service.WorkerEligibility.Issue;
import com.homerepair.servicerequest.dto.ServiceRequestResponses.Category;
import com.homerepair.servicerequest.dto.ServiceRequestResponses.Schedule;
import com.homerepair.servicerequest.entity.ServiceRequest;
import com.homerepair.servicerequest.entity.ServiceRequestAttachment;
import com.homerepair.servicerequest.enums.AttachmentMediaType;
import com.homerepair.servicerequest.enums.ServiceRequestStatus;
import com.homerepair.worker.dto.CategorySummary;
import com.homerepair.worker.dto.WorkerProfiles.ServiceArea;
import com.homerepair.worker.enums.WorkerAvailability;
import java.time.Instant;
import java.util.List;

/**
 * Worker-facing request views. They never contain the customer's identity, contact, street address,
 * address notes or original file names; only the province and ward are shown.
 */
public final class JobResponses {

  private JobResponses() {}

  static final int PREVIEW_LENGTH = 180;

  /** The worker's own quotation for a job, if any. */
  public record MyQuotation(Long id, QuotationStatus status, int revision, long estimatedTotal) {
    public static MyQuotation of(Quotation quotation) {
      return quotation == null
          ? null
          : new MyQuotation(
              quotation.getId(),
              quotation.getStatus(),
              quotation.getRevision(),
              quotation.getEstimatedTotal());
    }
  }

  public record JobSummary(
      Long id,
      String title,
      String descriptionPreview,
      Category category,
      String provinceName,
      String wardName,
      Schedule schedule,
      Long estimatedBudget,
      int photoCount,
      int videoCount,
      int quotationCount,
      MyQuotation myQuotation,
      boolean relevantExperience,
      Instant createdAt) {
    public static JobSummary of(ServiceRequest request, Quotation mine, boolean experienced) {
      String description = request.getDescription();
      return new JobSummary(
          request.getId(),
          request.getTitle(),
          description.length() > PREVIEW_LENGTH
              ? description.substring(0, PREVIEW_LENGTH).stripTrailing() + "…"
              : description,
          new Category(request.getCategory().getId(), request.getCategory().getName()),
          request.getAddress().getProvinceName(),
          request.getAddress().getWardName(),
          Schedule.of(request),
          request.getEstimatedBudget(),
          count(request, AttachmentMediaType.IMAGE),
          count(request, AttachmentMediaType.VIDEO),
          request.getActiveQuotationCount(),
          MyQuotation.of(mine),
          experienced,
          request.getCreatedAt());
    }
  }

  /** Attachment metadata without the customer's file name. */
  public record JobAttachment(
      Long id, AttachmentMediaType mediaType, String contentType, long sizeBytes) {
    static JobAttachment of(ServiceRequestAttachment attachment) {
      return new JobAttachment(
          attachment.getId(),
          attachment.getMediaType(),
          attachment.getContentType(),
          attachment.getSizeBytes());
    }
  }

  /**
   * Job details. Videos are listed only for the assigned worker, because they are stored unchanged
   * and may contain location metadata ({@code hiddenVideoCount} tells the others how many exist).
   * {@code quoteBlockedReason} explains why {@code canQuote} is false (null if it is true or the
   * worker already has an active quotation).
   */
  public record JobDetail(
      Long id,
      String title,
      String description,
      ServiceRequestStatus status,
      Category category,
      String provinceName,
      String wardName,
      Schedule schedule,
      Long estimatedBudget,
      List<JobAttachment> attachments,
      int hiddenVideoCount,
      int quotationCount,
      boolean canQuote,
      Issue quoteBlockedReason,
      MyQuotation myQuotation,
      boolean assignedToMe,
      CustomerContact customerContact,
      Instant createdAt,
      Instant updatedAt) {
    public static JobDetail of(
        ServiceRequest request,
        Quotation mine,
        boolean canQuote,
        Issue blocked,
        boolean assignedToMe) {
      return new JobDetail(
          request.getId(),
          request.getTitle(),
          request.getDescription(),
          request.getStatus(),
          new Category(request.getCategory().getId(), request.getCategory().getName()),
          request.getAddress().getProvinceName(),
          request.getAddress().getWardName(),
          Schedule.of(request),
          request.getEstimatedBudget(),
          request.getAttachments().stream()
              .filter(attachment ->
                  assignedToMe || attachment.getMediaType() == AttachmentMediaType.IMAGE)
              .map(JobAttachment::of)
              .toList(),
          assignedToMe ? 0 : count(request, AttachmentMediaType.VIDEO),
          request.getActiveQuotationCount(),
          canQuote,
          blocked,
          MyQuotation.of(mine),
          assignedToMe,
          assignedToMe ? CustomerContact.of(request) : null,
          request.getCreatedAt(),
          request.getUpdatedAt());
    }
  }

  /**
   * Whether the worker currently receives jobs, and what matching uses. {@code issues} lists
   * blocking problems (e.g. UNAVAILABLE, NO_SERVICE_AREAS).
   */
  public record Eligibility(
      boolean eligible,
      WorkerAvailability availability,
      List<CategorySummary> categories,
      List<ServiceArea> serviceAreas,
      List<Issue> issues) {}

  private static int count(ServiceRequest request, AttachmentMediaType type) {
    return (int)
        request.getAttachments().stream()
            .filter(attachment -> attachment.getMediaType() == type)
            .count();
  }
}
