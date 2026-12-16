package com.homerepair.worker.dto;

import com.homerepair.user.entity.User;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A user referenced by an application or history entry")
public record PersonResponse(
    @Schema(example = "1") Long id, @Schema(example = "System Admin") String fullName) {

  public static PersonResponse from(User user) {
    return user == null ? null : new PersonResponse(user.getId(), user.getFullName());
  }
}
