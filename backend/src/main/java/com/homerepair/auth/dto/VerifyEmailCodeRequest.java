package com.homerepair.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VerifyEmailCodeRequest(
    @Schema(example = "user@example.com")
        @NotBlank(message = "Email is required")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,
    @Schema(example = "123456")
        @NotBlank(message = "Code is required")
        @Pattern(regexp = "\\d{6}", message = "Code must be 6 digits")
        String code) {

  public VerifyEmailCodeRequest {
    email = email == null ? null : email.trim();
    code = code == null ? null : code.trim();
  }
}
