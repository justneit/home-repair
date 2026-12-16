package com.homerepair.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Either a new session ({@code SIGNED_IN}; the refresh cookie is set) or, for a Google account
 * without Home Repair account yet, {@code REGISTRATION_REQUIRED} with the data to prefill.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GoogleLoginResponse(
    @Schema(example = "SIGNED_IN") Result result,
    @Schema(description = "Only for SIGNED_IN") AuthResponse auth,
    @Schema(description = "Only for REGISTRATION_REQUIRED") String email,
    @Schema(description = "Only for REGISTRATION_REQUIRED") String fullName) {

  public enum Result {
    SIGNED_IN,
    REGISTRATION_REQUIRED
  }

  public static GoogleLoginResponse signedIn(AuthResponse auth) {
    return new GoogleLoginResponse(Result.SIGNED_IN, auth, null, null);
  }

  public static GoogleLoginResponse registrationRequired(String email, String fullName) {
    return new GoogleLoginResponse(Result.REGISTRATION_REQUIRED, null, email, fullName);
  }
}
