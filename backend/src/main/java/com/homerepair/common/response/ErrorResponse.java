package com.homerepair.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Map;

/** Error body returned by every API error. */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Structured API error")
public record ErrorResponse(
    @Schema(example = "400") int status,
    @Schema(example = "VALIDATION_ERROR") String code,
    @Schema(example = "Invalid request data") String message,
    @Schema(
            description = "Per-field validation messages (only for validation and conflict errors)",
            example = "{\"email\": \"Invalid email address\"}")
        Map<String, String> fieldErrors) {

  public static ErrorResponse of(ErrorCode code) {
    return of(code, null);
  }

  public static ErrorResponse of(ErrorCode code, Map<String, String> fieldErrors) {
    return new ErrorResponse(
        code.getStatus().value(), code.name(), code.getDefaultMessage(), fieldErrors);
  }

  public static ErrorResponse of(ApiException exception) {
    return of(exception.getErrorCode(), exception.getFieldErrors());
  }
}
