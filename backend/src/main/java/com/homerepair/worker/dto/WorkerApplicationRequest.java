package com.homerepair.worker.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

/**
 * A (re)submitted verification application of a signed-in worker. Sent as the JSON part {@code
 * data} of a multipart request; the files are separate parts.
 */
@Schema(description = "Verification application data (multipart part 'data', application/json)")
public record WorkerApplicationRequest(
    @Schema(
            example = "Nguyen Van A",
            description =
                "Full name as printed on the CCCD; updates the account name upon approval")
        @NotBlank(message = "Full name is required")
        @Size(max = 100, message = "Full name must be at most 100 characters")
        String fullName,
    @Schema(example = "[1, 3]")
        @NotEmpty(message = "Select at least one service category")
        @Size(max = 10, message = "Select at most 10 service categories")
        List<@NotNull Long> serviceCategoryIds,
    @Schema(example = "5")
        @NotNull(message = "Years of experience is required")
        @Min(value = 0, message = "Years of experience must be between 0 and 60")
        @Max(value = 60, message = "Years of experience must be between 0 and 60")
        Integer yearsOfExperience,
    @Schema(example = "Tôi có 5 năm kinh nghiệm sửa chữa điện dân dụng và điện lạnh.")
        @NotBlank(message = "Introduction is required")
        @Size(min = 30, max = 2000, message = "Introduction must be 30 to 2000 characters")
        String introduction,
    @Schema(example = "[\"Quận 1\", \"Quận 3\"]")
        @NotEmpty(message = "Enter at least one service area")
        @Size(max = 10, message = "Enter at most 10 service areas")
        List<
                @NotBlank(message = "Service area must not be blank")
                @Size(max = 100, message = "Service area must be at most 100 characters") String>
            serviceAreas,
    @Schema(example = "1990-05-20", description = "The worker must be at least 18 years old")
        @NotNull(message = "Date of birth is required")
        @Past(message = "Date of birth must be in the past")
        LocalDate dateOfBirth,
    @Schema(example = "12 Nguyễn Trãi, Phường Bến Thành, Quận 1, TP. Hồ Chí Minh")
        @NotBlank(message = "Residential address is required")
        @Size(min = 10, max = 255, message = "Residential address must be 10 to 255 characters")
        String residentialAddress,
    @Schema(
            example = "true",
            description = "Consent to processing of identity documents; must be true")
        @AssertTrue(message = "Consent to identity document processing is required")
        boolean identityDocumentConsent) {

  public WorkerApplicationRequest {
    fullName = fullName == null ? null : fullName.trim();
    introduction = introduction == null ? null : introduction.trim();
    residentialAddress = residentialAddress == null ? null : residentialAddress.trim();
    serviceAreas = ApplicationData.normalizeAreas(serviceAreas);
  }

  public ApplicationData toData() {
    return new ApplicationData(
        fullName,
        serviceCategoryIds,
        yearsOfExperience,
        introduction,
        serviceAreas,
        dateOfBirth,
        residentialAddress);
  }
}
