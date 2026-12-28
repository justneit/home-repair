package com.homerepair.worker.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.homerepair.worker.entity.WorkerVerificationEvent;
import com.homerepair.worker.enums.VerificationAction;
import com.homerepair.worker.enums.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "One entry of the verification decision history")
public record VerificationEventResponse(
    Long id,
    @Schema(example = "REJECTED") VerificationAction action,
    @Schema(example = "PENDING") VerificationStatus fromStatus,
    @Schema(example = "REJECTED") VerificationStatus toStatus,
    String reason,
    Long applicationId,
    @Schema(description = "Admin only") PersonResponse actor,
    Instant createdAt) {

  public static VerificationEventResponse from(
      WorkerVerificationEvent event, boolean includeActor) {
    return new VerificationEventResponse(
        event.getId(),
        event.getAction(),
        event.getFromStatus(),
        event.getToStatus(),
        // Approval notes are internal; the other reasons are meant for the worker.
        includeActor || event.getAction() != VerificationAction.APPROVED ? event.getReason() : null,
        event.getApplication() == null ? null : event.getApplication().getId(),
        includeActor ? PersonResponse.from(event.getActor()) : null,
        event.getCreatedAt());
  }
}
