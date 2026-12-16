package com.homerepair.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GoogleLoginRequest(
    @Schema(description = "ID token (credential) returned by Google Identity Services")
        @NotBlank(message = "Google credential is required")
        @Size(max = 4096, message = "Google credential is too long")
        String idToken) {

  @Override
  public String toString() {
    return "GoogleLoginRequest[]";
  }
}
