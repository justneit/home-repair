package com.homerepair.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(
    description =
        "Issued on login and refresh. The refresh token is NOT in the body; it is set as the"
            + " HttpOnly cookie hr_refresh_token.")
public record AuthResponse(
    @Schema(description = "JWT access token; send as 'Authorization: Bearer <token>'")
        String accessToken,
    @Schema(example = "Bearer") String tokenType,
    @Schema(description = "Access token lifetime in seconds", example = "900") long expiresIn,
    UserResponse user) {

  @Override
  public String toString() {
    return "AuthResponse[user=" + user + "]";
  }
}
