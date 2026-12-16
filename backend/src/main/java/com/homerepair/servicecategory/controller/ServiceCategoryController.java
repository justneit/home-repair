package com.homerepair.servicecategory.controller;

import com.homerepair.servicecategory.dto.ServiceCategoryResponse;
import com.homerepair.servicecategory.service.ServiceCategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/service-categories")
@Tag(name = "Service categories", description = "Public list of active service categories")
public class ServiceCategoryController {

  private final ServiceCategoryService service;

  public ServiceCategoryController(ServiceCategoryService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(summary = "Active service categories, in display order (public)")
  public List<ServiceCategoryResponse> listActive() {
    return service.listActive();
  }
}
