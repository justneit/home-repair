package com.homerepair.servicecategory.controller;

import com.homerepair.common.response.ErrorResponse;
import com.homerepair.config.OpenApiConfig;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.servicecategory.dto.ServiceCategoryRequest;
import com.homerepair.servicecategory.dto.ServiceCategoryResponse;
import com.homerepair.servicecategory.service.ServiceCategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/service-categories")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
@Tag(name = "Admin: service categories", description = "Manage service categories (ADMIN)")
public class AdminServiceCategoryController {

  private final ServiceCategoryService service;

  public AdminServiceCategoryController(ServiceCategoryService service) {
    this.service = service;
  }

  @GetMapping
  @Operation(summary = "All service categories, including inactive ones")
  public List<ServiceCategoryResponse> listAll() {
    return service.listAll();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(summary = "Create an active service category")
  @ApiResponse(responseCode = "201", description = "Created")
  @ApiResponse(
      responseCode = "409",
      description = "SERVICE_CATEGORY_NAME_EXISTS",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public ServiceCategoryResponse create(
      @AuthenticationPrincipal AuthenticatedUser admin,
      @Valid @RequestBody ServiceCategoryRequest request) {
    return service.create(request, admin.id());
  }

  @PutMapping("/{id}")
  @Operation(summary = "Update name, description and display order")
  @ApiResponse(responseCode = "200", description = "Updated")
  @ApiResponse(
      responseCode = "409",
      description = "SERVICE_CATEGORY_NAME_EXISTS",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public ServiceCategoryResponse update(
      @AuthenticationPrincipal AuthenticatedUser admin,
      @PathVariable Long id,
      @Valid @RequestBody ServiceCategoryRequest request) {
    return service.update(id, request, admin.id());
  }

  @PostMapping("/{id}/activate")
  @Operation(summary = "Activate a category (offered to new registrations again)")
  public ServiceCategoryResponse activate(
      @AuthenticationPrincipal AuthenticatedUser admin, @PathVariable Long id) {
    return service.setActive(id, true, admin.id());
  }

  @PostMapping("/{id}/deactivate")
  @Operation(
      summary = "Deactivate a category",
      description = "No longer offered to new applications; existing applications keep it.")
  public ServiceCategoryResponse deactivate(
      @AuthenticationPrincipal AuthenticatedUser admin, @PathVariable Long id) {
    return service.setActive(id, false, admin.id());
  }
}
