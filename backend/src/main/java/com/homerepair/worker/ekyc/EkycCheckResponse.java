package com.homerepair.worker.ekyc;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Admin only: workers only learn whether the check is still running. */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Automated identity check of an application (admin only)")
public record EkycCheckResponse(
    EkycStatus status,
    @Schema(description = "Only when COMPLETED") EkycOutcome outcome,
    List<EkycIssue> issues,
    @Schema(description = "The result comes from the mock provider and proves nothing")
        boolean simulated,
    @Schema(example = "1234") String idNumberLast4,
    @Schema(description = "Name read from the card") String fullName,
    @Schema(description = "Date of birth read from the card") LocalDate dateOfBirth,
    LocalDate expiryDate,
    @Schema(example = "97.5") BigDecimal faceSimilarity,
    Instant completedAt) {}
