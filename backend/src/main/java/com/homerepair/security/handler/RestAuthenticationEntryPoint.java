package com.homerepair.security.handler;

import com.homerepair.common.exception.ErrorCode;
import com.homerepair.security.filter.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * 401 for requests without valid authentication. Reports why a bearer token was rejected
 * (expired/invalid) when the JWT filter recorded it.
 */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

  private final SecurityErrorWriter errorWriter;

  public RestAuthenticationEntryPoint(SecurityErrorWriter errorWriter) {
    this.errorWriter = errorWriter;
  }

  @Override
  public void commence(
      HttpServletRequest request,
      HttpServletResponse response,
      AuthenticationException authException)
      throws IOException {
    Object tokenError = request.getAttribute(JwtAuthenticationFilter.TOKEN_ERROR_ATTRIBUTE);
    ErrorCode code = tokenError instanceof ErrorCode ec ? ec : ErrorCode.UNAUTHORIZED;
    errorWriter.write(response, code);
  }
}
