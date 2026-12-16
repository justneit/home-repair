package com.homerepair.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI metadata and the bearer JWT scheme used by Swagger UI's "Authorize" button. */
@Configuration
public class OpenApiConfig {

  public static final String BEARER_SCHEME = "bearerAuth";

  @Bean
  OpenAPI homeRepairOpenApi() {
    return new OpenAPI()
        .info(
            new Info()
                .title("Home Repair API")
                .version("v1")
                .description(
                    "Log in via POST /api/v1/auth/login, copy accessToken and paste it into"
                        + " Authorize. The refresh token is an HttpOnly cookie handled by the"
                        + " browser."))
        .components(
            new Components()
                .addSecuritySchemes(
                    BEARER_SCHEME,
                    new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")));
  }
}
