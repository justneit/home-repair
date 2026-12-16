package com.homerepair.auth.dto;

import com.homerepair.user.validation.ValidPassword;
import com.homerepair.user.validation.VietnamesePhoneNumber;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(
    description =
        "Public CUSTOMER registration. Workers must use POST /api/v1/auth/register/worker, which"
            + " requires identity verification documents.")
public record RegisterRequest(
    @Schema(example = "Nguyen Van A", maxLength = 100)
        @NotBlank(message = "Full name is required")
        @Size(max = 100, message = "Full name must be at most 100 characters")
        String fullName,
    @Schema(example = "user@example.com", description = "Stored lower-cased")
        @NotBlank(message = "Email is required")
        @Size(max = 255, message = "Email must be at most 255 characters")
        @Email(regexp = ".+@.+\\..+", message = "Invalid email address")
        String email,
    @Schema(
            example = "0901234567",
            description =
                "Vietnamese mobile number; +84/84 prefixes, spaces, dots and dashes are accepted"
                    + " and normalized to 0XXXXXXXXX")
        @NotBlank(message = "Phone number is required")
        @VietnamesePhoneNumber
        String phoneNumber,
    @Schema(
            example = "ExamplePassword123",
            description = "8 characters to 72 UTF-8 bytes (BCrypt limit)")
        @NotNull(message = "Password is required")
        @ValidPassword
        String password,
    @Schema(
            example = "CUSTOMER",
            allowableValues = {"CUSTOMER"})
        @NotBlank(message = "Role is required")
        @Pattern(
            regexp = "CUSTOMER",
            message = "Role must be CUSTOMER; workers register via /api/v1/auth/register/worker")
        String role,
    @Schema(description = "Token from POST /api/v1/auth/email-verification/verify for this email")
        @NotBlank(message = "Email verification is required")
        String emailVerificationToken) {

  /** Surrounding whitespace is not an input error; it is removed before validation. */
  public RegisterRequest {
    email = email == null ? null : email.trim();
    phoneNumber = phoneNumber == null ? null : phoneNumber.trim();
  }

  @Override
  public String toString() {
    return "RegisterRequest[email=" + email + ", role=" + role + "]";
  }
}
