package com.homerepair.worker.controller;

import com.homerepair.common.response.ErrorResponse;
import com.homerepair.config.OpenApiConfig;
import com.homerepair.security.AuthenticatedUser;
import com.homerepair.worker.dto.WorkerProfileResponse;
import com.homerepair.worker.service.WorkerVerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Service-provider functionality: only APPROVED workers (enforced in SecurityConfig). */
@RestController
@RequestMapping("/api/v1/worker/profile")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
@Tag(name = "Worker", description = "Service-provider functions (approved WORKER only)")
public class WorkerProfileController {

  private final WorkerVerificationService verificationService;

  public WorkerProfileController(WorkerVerificationService verificationService) {
    this.verificationService = verificationService;
  }

  @GetMapping
  @Operation(summary = "The approved worker's professional profile")
  @ApiResponse(responseCode = "200", description = "Profile")
  @ApiResponse(
      responseCode = "403",
      description = "WORKER_VERIFICATION_REQUIRED (not approved) or FORBIDDEN (not a worker)",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public WorkerProfileResponse profile(@AuthenticationPrincipal AuthenticatedUser principal) {
    return verificationService.profile(principal.id());
  }
}
