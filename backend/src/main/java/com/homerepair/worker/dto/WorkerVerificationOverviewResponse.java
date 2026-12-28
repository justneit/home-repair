package com.homerepair.worker.dto;

import com.homerepair.worker.enums.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "The signed-in worker's verification status, application and history")
public record WorkerVerificationOverviewResponse(
    @Schema(description = "Effective verification status", example = "APPROVED")
        VerificationStatus status,
    @Schema(description = "Whether the worker may submit a (new) application now")
        boolean canSubmit,
    @Schema(description = "Account name, used to prefill the form") String fullName,
    @Schema(description = "Most recent application, null if none was submitted")
        ApplicationResponse currentApplication,
    @Schema(description = "Whether the automated identity check has not finished yet")
        boolean identityCheckRunning,
    List<VerificationEventResponse> history) {}
