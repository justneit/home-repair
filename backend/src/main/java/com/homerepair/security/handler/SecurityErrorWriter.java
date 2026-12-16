package com.homerepair.security.handler;

import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.response.ErrorResponse;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Writes {@link ErrorResponse} bodies from security filters (outside Spring MVC). */
@Component
public class SecurityErrorWriter {

  private final JsonMapper jsonMapper;

  public SecurityErrorWriter(JsonMapper jsonMapper) {
    this.jsonMapper = jsonMapper;
  }

  public void write(HttpServletResponse response, ErrorCode code) throws IOException {
    response.setStatus(code.getStatus().value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding("UTF-8");
    jsonMapper.writeValue(response.getOutputStream(), ErrorResponse.of(code));
  }
}
