package com.homerepair.worker.dto;

import com.homerepair.user.enums.AccountStatus;
import com.homerepair.worker.ekyc.EkycCheckResponse;
import com.homerepair.worker.enums.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(description = "Everything an administrator needs to review one application")
public record AdminApplicationDetailResponse(
    WorkerAccount worker,
    ApplicationResponse application,
    @Schema(description = "Automated identity check; null if none was run") EkycCheckResponse ekyc,
    @Schema(description = "Whether this is the worker's current application") boolean current,
    @Schema(description = "Decisions that are allowed right now") List<String> allowedActions,
    @Schema(description = "All applications of this worker, newest first")
        List<ApplicationListItem> applications,
    @Schema(description = "Full decision history of this worker, oldest first")
        List<VerificationEventResponse> history) {

  public record WorkerAccount(
      Long userId,
      String fullName,
      String email,
      String phoneNumber,
      AccountStatus accountStatus,
      VerificationStatus verificationStatus,
      Instant registeredAt) {}

  public record ApplicationListItem(Long id, VerificationStatus status, Instant submittedAt) {}
}
