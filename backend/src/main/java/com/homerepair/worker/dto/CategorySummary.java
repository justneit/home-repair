package com.homerepair.worker.dto;

import com.homerepair.servicecategory.entity.ServiceCategory;
import io.swagger.v3.oas.annotations.media.Schema;

public record CategorySummary(
    @Schema(example = "1") Long id,
    @Schema(example = "Điện dân dụng") String name,
    @Schema(example = "true") boolean active) {

  public static CategorySummary from(ServiceCategory category) {
    return new CategorySummary(category.getId(), category.getName(), category.isActive());
  }
}
