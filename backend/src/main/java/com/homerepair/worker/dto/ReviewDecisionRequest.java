package com.homerepair.worker.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Reason for rejecting an application or revoking an approval")
public record ReviewDecisionRequest(
    @Schema(example = "Ảnh mặt trước CCCD bị mờ, vui lòng chụp lại.", maxLength = 1000)
        @NotBlank(message = "Reason is required")
        @Size(min = 5, max = 1000, message = "Reason must be 5 to 1000 characters")
        String reason) {

  public ReviewDecisionRequest {
    reason = reason == null ? null : reason.trim();
  }
}
