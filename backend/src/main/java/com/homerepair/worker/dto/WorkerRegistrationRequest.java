package com.homerepair.worker.dto;

import com.homerepair.user.validation.ValidPassword;
import com.homerepair.user.validation.VietnamesePhoneNumber;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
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
 * Worker registration: account data plus the first verification application. Sent as the JSON part
 * {@code data} of a multipart request; the files are separate parts.
 */
@Schema(description = "Worker registration data (multipart part 'data', application/json)")
public record WorkerRegistrationRequest(
    @Schema(example = "Nguyen Van A", maxLength = 100)
        @NotBlank(message = "Full name is required")
        @Size(max = 100, message = "Full name must be at most 100 characters")
        String fullName,
    @Schema(example = "worker@example.com")
        @NotBlank(message = "Email is required")
        @Size(max = 255, message = "Email must be at most 255 characters")
        @Email(regexp = ".+@.+\\..+", message = "Invalid email address")
        String email,
    @Schema(example = "0901234567")
        @NotBlank(message = "Phone number is required")
        @VietnamesePhoneNumber
        String phoneNumber,
    @Schema(example = "ExamplePassword123")
        @NotNull(message = "Password is required")
        @ValidPassword
        String password,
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
    @Schema(example = "true", description = "Consent to processing of identity documents")
        @AssertTrue(message = "Consent to identity document processing is required")
        boolean identityDocumentConsent,
    @Schema(description = "Token from POST /api/v1/auth/email-verification/verify for this email")
        @NotBlank(message = "Email verification is required")
        String emailVerificationToken) {

  public WorkerRegistrationRequest {
    email = email == null ? null : email.trim();
    phoneNumber = phoneNumber == null ? null : phoneNumber.trim();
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

  @Override
  public String toString() {
    return "WorkerRegistrationRequest[email=" + email + "]";
  }
}
