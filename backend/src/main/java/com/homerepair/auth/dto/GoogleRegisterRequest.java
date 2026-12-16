package com.homerepair.auth.dto;

import com.homerepair.user.validation.VietnamesePhoneNumber;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Completes a customer account for a first-time Google sign-in")
public record GoogleRegisterRequest(
    @Schema(description = "The same Google ID token (valid for about one hour)")
        @NotBlank(message = "Google credential is required")
        @Size(max = 4096, message = "Google credential is too long")
        String idToken,
    @Schema(example = "Nguyen Van A")
        @NotBlank(message = "Full name is required")
        @Size(max = 100, message = "Full name must be at most 100 characters")
        String fullName,
    @Schema(example = "0901234567")
        @NotBlank(message = "Phone number is required")
        @VietnamesePhoneNumber
        String phoneNumber) {

  public GoogleRegisterRequest {
    fullName = fullName == null ? null : fullName.trim();
    phoneNumber = phoneNumber == null ? null : phoneNumber.trim();
  }

  @Override
  public String toString() {
    return "GoogleRegisterRequest[]";
  }
}
