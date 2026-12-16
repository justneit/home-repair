package com.homerepair.servicecategory.dto;

import com.homerepair.servicecategory.entity.ServiceCategory;
import io.swagger.v3.oas.annotations.media.Schema;

public record ServiceCategoryResponse(
    @Schema(example = "1") Long id,
    @Schema(example = "Điện dân dụng") String name,
    @Schema(example = "Lắp đặt, sửa chữa hệ thống điện trong nhà") String description,
    @Schema(example = "true") boolean active,
    @Schema(example = "10") int displayOrder) {

  public static ServiceCategoryResponse from(ServiceCategory category) {
    return new ServiceCategoryResponse(
        category.getId(),
        category.getName(),
        category.getDescription(),
        category.isActive(),
        category.getDisplayOrder());
  }
}
