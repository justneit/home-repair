package com.homerepair.worker.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Optional note; required when the automated identity check did not pass")
public record ApproveRequest(
    @Schema(example = "Đã gọi video đối chiếu CCCD gốc.")
        @Size(max = 1000, message = "Reason must be at most 1000 characters")
        String reason) {

  public ApproveRequest {
    reason = reason == null || reason.isBlank() ? null : reason.trim();
  }
}
