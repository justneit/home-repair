package com.homerepair.common.exception;

import org.springframework.http.HttpStatus;

/** Stable, machine-readable error codes returned in {@code ErrorResponse.code}. */
public enum ErrorCode {
  VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Invalid request data"),
  MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Malformed request body"),
  EMAIL_ALREADY_EXISTS(HttpStatus.CONFLICT, "Email address is already registered"),
  PHONE_NUMBER_ALREADY_EXISTS(HttpStatus.CONFLICT, "Phone number is already registered"),
  EMAIL_NOT_VERIFIED(HttpStatus.BAD_REQUEST, "Email address has not been verified"),
  VERIFICATION_CODE_INVALID(HttpStatus.BAD_REQUEST, "Verification code is incorrect"),
  VERIFICATION_CODE_EXPIRED(
      HttpStatus.BAD_REQUEST, "Verification code has expired or was already used"),
  VERIFICATION_CODE_ATTEMPTS_EXCEEDED(
      HttpStatus.BAD_REQUEST, "Too many incorrect codes; request a new code"),
  VERIFICATION_CODE_RATE_LIMITED(
      HttpStatus.TOO_MANY_REQUESTS, "Please wait before requesting another code"),
  EMAIL_DELIVERY_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "The email could not be sent"),
  GOOGLE_LOGIN_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not available"),
  GOOGLE_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "Google sign-in failed"),
  GOOGLE_ACCOUNT_NOT_ALLOWED(
      HttpStatus.FORBIDDEN, "Google sign-in is only available for customer accounts"),
  INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password"),
  ACCOUNT_INACTIVE(HttpStatus.FORBIDDEN, "Account is inactive"),
  ACCOUNT_SUSPENDED(HttpStatus.FORBIDDEN, "Account is suspended"),
  UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Authentication is required"),
  TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Access token has expired"),
  INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "Access token is invalid"),
  REFRESH_TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "Refresh token is missing or invalid"),
  REFRESH_TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Refresh token has expired"),
  REFRESH_TOKEN_REVOKED(HttpStatus.UNAUTHORIZED, "Refresh token has been revoked"),
  FORBIDDEN(HttpStatus.FORBIDDEN, "You do not have permission to access this resource"),
  INVALID_ORIGIN(HttpStatus.FORBIDDEN, "Request origin is not allowed"),
  WORKER_VERIFICATION_REQUIRED(
      HttpStatus.FORBIDDEN, "Worker verification must be approved to use this function"),
  VERIFICATION_STATUS_CONFLICT(
      HttpStatus.CONFLICT, "The action is not allowed in the current verification status"),
  SERVICE_REQUEST_STATUS_CONFLICT(
      HttpStatus.CONFLICT, "The action is not allowed in the current service request status"),
  SERVICE_REQUEST_HAS_ACTIVE_QUOTATIONS(
      HttpStatus.CONFLICT,
      "The request has active quotations and cannot be changed; cancel and recreate it instead"),
  QUOTATION_STATUS_CONFLICT(
      HttpStatus.CONFLICT, "The action is not allowed in the current quotation status"),
  QUOTATION_ALREADY_SUBMITTED(
      HttpStatus.CONFLICT, "You already have an active quotation for this request"),
  SERVICE_REQUEST_DUPLICATE(HttpStatus.CONFLICT, "An active request already describes this repair"),
  SERVICE_REQUEST_EXPIRED(HttpStatus.CONFLICT, "The service request has expired"),
  CUSTOMER_PAYMENT_OVERDUE(HttpStatus.CONFLICT, "An outstanding invoice is overdue"),
  QUOTATION_EXPIRED(HttpStatus.CONFLICT, "Quotation expired"),
  WORKER_HAS_OPEN_BOOKINGS(HttpStatus.CONFLICT, "Resolve outstanding bookings before revocation"),
  BOOKING_CODE_INVALID(HttpStatus.CONFLICT, "Invalid or expired arrival code"),
  QUOTATION_CHANGED(
      HttpStatus.CONFLICT, "The quotation was changed by the worker; review it again"),
  QUOTATION_WORKER_INELIGIBLE(
      HttpStatus.CONFLICT, "The worker of this quotation can currently not take the job"),
  REVIEW_CONFLICT(HttpStatus.CONFLICT, "Đánh giá đã thay đổi hoặc không còn đủ điều kiện."),
  BOOKING_STATUS_CONFLICT(
      HttpStatus.CONFLICT, "The action is not allowed in the current booking status"),
  BOOKING_SCHEDULE_CONFLICT(
      HttpStatus.CONFLICT, "The worker already has an appointment at this time"),
  BOOKING_ADJUSTMENT_PENDING(
      HttpStatus.CONFLICT, "A price adjustment is waiting for the customer's decision"),
  BOOKING_RESCHEDULE_PENDING(
      HttpStatus.CONFLICT, "An appointment change is waiting for a response"),
  BOOKING_ACTION_TOO_EARLY(
      HttpStatus.CONFLICT, "This action is only possible after the appointment time"),
  WORKER_FINANCIALLY_RESTRICTED(
      HttpStatus.CONFLICT,
      "The worker's financial obligations do not allow taking new work right now"),
  PAYMENT_STATUS_CONFLICT(
      HttpStatus.CONFLICT, "The action is not allowed in the current payment status"),
  PAYMENT_ONLINE_PENDING(
      HttpStatus.CONFLICT, "An online payment is still being processed; wait for its result"),
  FINANCE_STATUS_CONFLICT(
      HttpStatus.CONFLICT, "The action is not allowed in the current financial status"),
  INSUFFICIENT_BALANCE(HttpStatus.CONFLICT, "The available balance is not sufficient"),
  BANK_ACCOUNT_NOT_VERIFIED(
      HttpStatus.CONFLICT, "A verified bank account is required for withdrawals"),
  WALLET_FROZEN(HttpStatus.CONFLICT, "The wallet is frozen by an administrator"),
  PAYMENT_PROVIDER_UNAVAILABLE(
      HttpStatus.SERVICE_UNAVAILABLE, "The payment provider is currently not available"),
  WORKER_UNAVAILABLE(
      HttpStatus.FORBIDDEN, "Turn on availability to discover jobs and send quotations"),
  ACCOUNT_STATUS_CONFLICT(
      HttpStatus.CONFLICT, "The action is not allowed in the current account status"),
  DISPUTE_STATUS_CONFLICT(
      HttpStatus.CONFLICT, "The case was changed or does not allow this action; reload it"),
  DISPUTE_ALREADY_OPEN(
      HttpStatus.CONFLICT, "An active case for this booking and issue already exists"),
  SETTINGS_CONFLICT(
      HttpStatus.CONFLICT, "The setting was changed by another administrator; reload it"),
  SERVICE_CATEGORY_NAME_EXISTS(HttpStatus.CONFLICT, "Service category name already exists"),
  CHAT_CLOSED(HttpStatus.CONFLICT, "Cuộc trò chuyện đã đóng."),
  CHAT_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Bạn gửi quá nhanh. Vui lòng thử lại sau."),
  GEOCODING_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Address search is not available"),
  GEOCODING_RATE_LIMITED(
      HttpStatus.TOO_MANY_REQUESTS, "Too many address searches; please wait a moment"),
  FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "Uploaded file or request is too large"),
  NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
  METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "HTTP method not allowed"),
  UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type"),
  INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");

  private final HttpStatus status;
  private final String defaultMessage;

  ErrorCode(HttpStatus status, String defaultMessage) {
    this.status = status;
    this.defaultMessage = defaultMessage;
  }

  public HttpStatus getStatus() {
    return status;
  }

  public String getDefaultMessage() {
    return defaultMessage;
  }
}
