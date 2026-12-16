package com.homerepair.servicecategory.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Create or update a service category")
public record ServiceCategoryRequest(
    @Schema(example = "Lắp đặt camera", maxLength = 100)
        @NotBlank(message = "Name is required")
        @Size(max = 100, message = "Name must be at most 100 characters")
        String name,
    @Schema(example = "Lắp đặt và sửa chữa camera an ninh", maxLength = 500)
        @Size(max = 500, message = "Description must be at most 500 characters")
        String description,
    @Schema(example = "90", description = "Lower values are listed first")
        @Min(value = 0, message = "Display order must be between 0 and 10000")
        @Max(value = 10000, message = "Display order must be between 0 and 10000")
        int displayOrder) {

  public ServiceCategoryRequest {
    name = name == null ? null : name.trim().replaceAll("\\s+", " ");
    description = description == null || description.isBlank() ? null : description.trim();
  }
}
