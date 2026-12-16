package com.homerepair.worker.dto;

import com.homerepair.worker.enums.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(description = "Professional profile of an approved worker")
public record WorkerProfileResponse(
    @Schema(example = "Nguyen Van A") String fullName,
    @Schema(example = "APPROVED") VerificationStatus verificationStatus,
    Instant approvedAt,
    int yearsOfExperience,
    String introduction,
    List<CategorySummary> serviceCategories,
    List<String> serviceAreas,
    @Schema(description = "Document id of the profile photo (served by the owner endpoint)")
        Long profilePhotoDocumentId) {}
