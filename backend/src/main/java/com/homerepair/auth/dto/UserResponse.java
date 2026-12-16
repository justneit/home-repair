package com.homerepair.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.AccountStatus;
import com.homerepair.user.enums.Role;
import com.homerepair.worker.enums.VerificationStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(description = "Safe account information (never contains credentials)")
public record UserResponse(
    @Schema(example = "1") Long id,
    @Schema(example = "Nguyen Van A") String fullName,
    @Schema(example = "user@example.com") String email,
    @Schema(example = "0901234567") String phoneNumber,
    @Schema(example = "CUSTOMER") Role role,
    @Schema(example = "ACTIVE") AccountStatus status,
    Instant createdAt,
    boolean googleOnly,
    @JsonInclude(JsonInclude.Include.NON_NULL) String avatarUrl,
    @Schema(
            example = "PENDING",
            description =
                "Only for WORKER accounts: UNVERIFIED, PENDING, APPROVED, REJECTED or REVOKED."
                    + " Read from the database on every call; never part of the access token.")
        @JsonInclude(JsonInclude.Include.NON_NULL)
        VerificationStatus workerVerificationStatus) {

  private static String avatarUrl(String key) {
    return key == null
        ? null
        : "/v1/customer/profile/photo?v=" + key.substring(key.lastIndexOf('/') + 1);
  }

  /**
   * @param workerVerificationStatus the worker's status, {@code null} for other roles
   */
  public static UserResponse from(User user, VerificationStatus workerVerificationStatus) {
    return new UserResponse(
        user.getId(),
        user.getFullName(),
        user.getEmail(),
        user.getPhoneNumber(),
        user.getRole(),
        user.getStatus(),
        user.getCreatedAt(),
        user.getPasswordHash() == null,
        avatarUrl(user.getAvatarStorageKey()),
        workerVerificationStatus);
  }
}
