package com.homerepair.auth.dto;

import com.homerepair.user.validation.VietnamesePhoneNumber;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request a 6-digit email verification code before registering")
public record SendVerificationCodeRequest(
    @Schema(example = "user@example.com")
        @NotBlank(message = "Email is required")
        @Size(max = 255, message = "Email must be at most 255 characters")
        @Email(regexp = ".+@.+\\..+", message = "Invalid email address")
        String email,
    @Schema(
            example = "0901234567",
            description = "Optional: also checked for duplicates so the user learns it early")
        @VietnamesePhoneNumber
        String phoneNumber) {

  public SendVerificationCodeRequest {
    email = email == null ? null : email.trim();
    phoneNumber = phoneNumber == null || phoneNumber.isBlank() ? null : phoneNumber.trim();
  }
}
