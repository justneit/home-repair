package com.homerepair.common.exception;

import com.homerepair.common.response.ErrorResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Translates exceptions into {@link ErrorResponse} bodies without leaking internal details. */
@RestControllerAdvice
public class GlobalExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ErrorResponse> handleApiException(ApiException ex) {
    return build(ErrorResponse.of(ex));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
    Map<String, String> fieldErrors = new LinkedHashMap<>();
    ex.getBindingResult()
        .getFieldErrors()
        .forEach(error -> fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage()));
    return build(ErrorResponse.of(ErrorCode.VALIDATION_ERROR, fieldErrors));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
    return build(ErrorResponse.of(ErrorCode.MALFORMED_REQUEST));
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
    return build(
        ErrorResponse.of(ErrorCode.VALIDATION_ERROR, Map.of(ex.getName(), "Invalid value")));
  }

  @ExceptionHandler(MissingServletRequestPartException.class)
  ResponseEntity<ErrorResponse> handleMissingPart(MissingServletRequestPartException ex) {
    return build(
        ErrorResponse.of(
            ErrorCode.VALIDATION_ERROR, Map.of(ex.getRequestPartName(), "This part is required")));
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  ResponseEntity<ErrorResponse> handleUploadTooLarge(MaxUploadSizeExceededException ex) {
    return build(ErrorResponse.of(ErrorCode.FILE_TOO_LARGE));
  }

  /** Any other unparseable multipart request. Must come after the more specific handlers. */
  @ExceptionHandler(MultipartException.class)
  ResponseEntity<ErrorResponse> handleMultipart(MultipartException ex) {
    return build(ErrorResponse.of(ErrorCode.MALFORMED_REQUEST));
  }

  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<ErrorResponse> handleNotFound(NoResourceFoundException ex) {
    return build(ErrorResponse.of(ErrorCode.NOT_FOUND));
  }

  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  ResponseEntity<ErrorResponse> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
    return build(ErrorResponse.of(ErrorCode.METHOD_NOT_ALLOWED));
  }

  @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
  ResponseEntity<ErrorResponse> handleMediaType(HttpMediaTypeNotSupportedException ex) {
    return build(ErrorResponse.of(ErrorCode.UNSUPPORTED_MEDIA_TYPE));
  }

  /** Thrown by method security inside controllers; must not fall through to the 500 handler. */
  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    boolean anonymous =
        authentication == null || authentication instanceof AnonymousAuthenticationToken;
    return build(ErrorResponse.of(anonymous ? ErrorCode.UNAUTHORIZED : ErrorCode.FORBIDDEN));
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException ex) {
    return build(ErrorResponse.of(ErrorCode.UNAUTHORIZED));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
    log.error("Unexpected error", ex);
    return build(ErrorResponse.of(ErrorCode.INTERNAL_ERROR));
  }

  private static ResponseEntity<ErrorResponse> build(ErrorResponse body) {
    return ResponseEntity.status(body.status()).body(body);
  }
}
