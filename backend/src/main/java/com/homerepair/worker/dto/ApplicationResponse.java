package com.homerepair.worker.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.homerepair.worker.entity.WorkerVerificationApplication;
import com.homerepair.worker.enums.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/** A submitted application. Reviewer identities are only included for administrators. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApplicationResponse(
    @Schema(example = "7") Long id,
    @Schema(example = "PENDING") VerificationStatus status,
    @Schema(example = "Nguyen Van A") String fullName,
    @Schema(example = "1990-05-20") LocalDate dateOfBirth,
    String residentialAddress,
    @Schema(example = "5") int yearsOfExperience,
    String introduction,
    List<CategorySummary> serviceCategories,
    List<String> serviceAreas,
    List<DocumentResponse> documents,
    Instant submittedAt,
    Instant reviewedAt,
    @Schema(description = "Admin only") PersonResponse reviewedBy,
    String rejectionReason,
    Instant revokedAt,
    @Schema(description = "Admin only") PersonResponse revokedBy,
    String revocationReason) {

  public static ApplicationResponse from(
      WorkerVerificationApplication application, boolean includeReviewers) {
    return new ApplicationResponse(
        application.getId(),
        application.getStatus(),
        application.getFullName(),
        application.getDateOfBirth(),
        application.getResidentialAddress(),
        application.getYearsOfExperience(),
        application.getIntroduction(),
        application.getCategories().stream()
            .sorted(Comparator.comparingInt(c -> c.getDisplayOrder()))
            .map(CategorySummary::from)
            .toList(),
        List.copyOf(application.getServiceAreas()),
        application.getDocuments().stream().map(DocumentResponse::from).toList(),
        application.getSubmittedAt(),
        application.getReviewedAt(),
        includeReviewers ? PersonResponse.from(application.getReviewedBy()) : null,
        application.getRejectionReason(),
        application.getRevokedAt(),
        includeReviewers ? PersonResponse.from(application.getRevokedBy()) : null,
        application.getRevocationReason());
  }
}
