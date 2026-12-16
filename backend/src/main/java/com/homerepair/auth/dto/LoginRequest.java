package com.homerepair.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
    @Schema(example = "user@example.com")
        @NotBlank(message = "Email is required")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,
    @Schema(example = "ExamplePassword123")
        @NotBlank(message = "Password is required")
        @Size(max = 255, message = "Password is too long")
        String password) {

  public LoginRequest {
    email = email == null ? null : email.trim();
  }

  @Override
  public String toString() {
    return "LoginRequest[email=" + email + "]";
  }
}
