package com.homerepair.common.exception;

import java.util.Map;

/** Business exception translated into an {@code ErrorResponse} by the global handler. */
public class ApiException extends RuntimeException {

  private final ErrorCode errorCode;
  private final Map<String, String> fieldErrors;

  public ApiException(ErrorCode errorCode) {
    this(errorCode, null);
  }

  public ApiException(ErrorCode errorCode, Map<String, String> fieldErrors) {
    super(errorCode.getDefaultMessage());
    this.errorCode = errorCode;
    this.fieldErrors = fieldErrors;
  }

  public ErrorCode getErrorCode() {
    return errorCode;
  }

  public Map<String, String> getFieldErrors() {
    return fieldErrors;
  }
}
