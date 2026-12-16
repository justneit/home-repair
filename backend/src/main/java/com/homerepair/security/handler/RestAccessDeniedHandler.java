package com.homerepair.security.handler;

import com.homerepair.common.exception.ErrorCode;
import com.homerepair.worker.security.ApprovedWorkerAuthorizationManager;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * 403 for authenticated users without the required role, or {@code WORKER_VERIFICATION_REQUIRED}
 * for workers whose verification is not approved.
 */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

  private final SecurityErrorWriter errorWriter;

  public RestAccessDeniedHandler(SecurityErrorWriter errorWriter) {
    this.errorWriter = errorWriter;
  }

  @Override
  public void handle(
      HttpServletRequest request,
      HttpServletResponse response,
      AccessDeniedException accessDeniedException)
      throws IOException {
    boolean verificationRequired =
        Boolean.TRUE.equals(
            request.getAttribute(
                ApprovedWorkerAuthorizationManager.VERIFICATION_REQUIRED_ATTRIBUTE));
    errorWriter.write(
        response,
        verificationRequired ? ErrorCode.WORKER_VERIFICATION_REQUIRED : ErrorCode.FORBIDDEN);
  }
}
