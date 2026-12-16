package com.homerepair.worker.dto;

import com.homerepair.user.entity.User;
import com.homerepair.worker.entity.WorkerVerificationApplication;
import com.homerepair.worker.enums.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(description = "One row of the admin verification list (the worker's current application)")
public record AdminApplicationSummaryResponse(
    @Schema(example = "7") Long applicationId,
    @Schema(example = "3") Long userId,
    @Schema(example = "Nguyen Van A") String fullName,
    @Schema(example = "worker@example.com") String email,
    @Schema(example = "0901234567") String phoneNumber,
    @Schema(example = "PENDING") VerificationStatus status,
    int yearsOfExperience,
    List<String> serviceCategories,
    Instant submittedAt,
    Instant reviewedAt) {

  public static AdminApplicationSummaryResponse from(WorkerVerificationApplication application) {
    User user = application.getProfile().getUser();
    return new AdminApplicationSummaryResponse(
        application.getId(),
        user.getId(),
        application.getFullName(),
        user.getEmail(),
        user.getPhoneNumber(),
        application.getStatus(),
        application.getYearsOfExperience(),
        application.getCategories().stream().map(c -> c.getName()).sorted().toList(),
        application.getSubmittedAt(),
        application.getStatus() == VerificationStatus.REVOKED
            ? application.getRevokedAt()
            : application.getReviewedAt());
  }
}
