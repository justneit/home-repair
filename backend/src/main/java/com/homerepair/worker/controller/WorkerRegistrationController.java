package com.homerepair.worker.controller;

import com.homerepair.auth.dto.UserResponse;
import com.homerepair.common.response.ErrorResponse;
import com.homerepair.worker.dto.ApplicationFiles;
import com.homerepair.worker.dto.RegistrationRequirementsResponse;
import com.homerepair.worker.dto.WorkerRegistrationRequest;
import com.homerepair.worker.ekyc.EkycService;
import com.homerepair.worker.service.WorkerRegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Encoding;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
public class WorkerRegistrationController {

  private final WorkerRegistrationService registrationService;
  private final EkycService ekyc;

  public WorkerRegistrationController(
      WorkerRegistrationService registrationService, EkycService ekyc) {
    this.registrationService = registrationService;
    this.ekyc = ekyc;
  }

  @GetMapping("/register/worker/requirements")
  @Operation(summary = "Whether an application needs a face photo (public)")
  public RegistrationRequirementsResponse requirements() {
    return new RegistrationRequirementsResponse(ekyc.enabled());
  }

  @PostMapping(path = "/register/worker", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  @Operation(
      summary = "Register a WORKER account with a verification application",
      description =
          "multipart/form-data with the JSON part 'data' (application/json) and the image parts"
              + " profilePhoto, idCardFront and idCardBack (JPEG/PNG/WEBP, max. 5 MB each),"
              + " facePhoto while eKYC is enabled or else portrait (same formats),"
              + " plus up to 5 optional 'certificates' (JPEG/PNG/WEBP/PDF). Creates an ACTIVE"
              + " account with verification status PENDING. All or nothing: on any error no"
              + " account and no files are kept.",
      requestBody =
          @io.swagger.v3.oas.annotations.parameters.RequestBody(
              content =
                  @Content(
                      mediaType = MediaType.MULTIPART_FORM_DATA_VALUE,
                      encoding =
                          @Encoding(
                              name = "data",
                              contentType = MediaType.APPLICATION_JSON_VALUE))))
  @ApiResponse(responseCode = "201", description = "Account created; verification PENDING")
  @ApiResponse(
      responseCode = "400",
      description = "VALIDATION_ERROR (fieldErrors name the invalid fields or file parts)",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "409",
      description = "EMAIL_ALREADY_EXISTS or PHONE_NUMBER_ALREADY_EXISTS",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  @ApiResponse(
      responseCode = "413",
      description = "FILE_TOO_LARGE",
      content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
  public UserResponse registerWorker(
      @Valid @RequestPart("data") WorkerRegistrationRequest data,
      @RequestPart(name = "profilePhoto", required = false) MultipartFile profilePhoto,
      @RequestPart(name = "idCardFront", required = false) MultipartFile idCardFront,
      @RequestPart(name = "idCardBack", required = false) MultipartFile idCardBack,
      @RequestPart(name = "portrait", required = false) MultipartFile portrait,
      @RequestPart(name = "facePhoto", required = false) MultipartFile facePhoto,
      @RequestPart(name = "certificates", required = false) List<MultipartFile> certificates) {
    return registrationService.register(
        data,
        new ApplicationFiles(
            profilePhoto, idCardFront, idCardBack, portrait, facePhoto, certificates));
  }
}
