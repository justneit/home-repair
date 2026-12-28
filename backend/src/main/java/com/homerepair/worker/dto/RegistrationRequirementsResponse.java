package com.homerepair.worker.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "What an application must contain with the current server configuration")
public record RegistrationRequirementsResponse(
    @Schema(
            description =
                "Whether a face photo taken with the camera for the automated identity check is required")
        boolean facePhotoRequired) {}
