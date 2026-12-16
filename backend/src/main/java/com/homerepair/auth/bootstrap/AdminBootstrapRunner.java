package com.homerepair.auth.bootstrap;

import com.homerepair.auth.dto.RegisterRequest;
import com.homerepair.common.exception.ApiException;
import com.homerepair.user.entity.User;
import com.homerepair.user.enums.Role;
import com.homerepair.user.service.UserService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the initial ADMIN account on startup when explicitly enabled.
 *
 * <p>Idempotent: if an account with the configured email exists, nothing is changed — an existing
 * admin keeps its credentials and a CUSTOMER/WORKER account is never promoted. Invalid
 * configuration aborts startup. The password is never logged.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

  private final AdminBootstrapProperties properties;
  private final UserService userService;
  private final Validator validator;

  public AdminBootstrapRunner(
      AdminBootstrapProperties properties, UserService userService, Validator validator) {
    this.properties = properties;
    this.userService = userService;
    this.validator = validator;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (!properties.enabled()) {
      return;
    }
    validateConfiguration();

    Optional<User> existing = userService.findByEmail(properties.email());
    if (existing.isPresent()) {
      if (existing.get().getRole() == Role.ADMIN) {
        log.info(
            "Admin bootstrap: admin account {} already exists; skipping",
            existing.get().getEmail());
      } else {
        log.warn(
            "Admin bootstrap: {} belongs to a {} account; it will NOT be promoted to ADMIN",
            existing.get().getEmail(),
            existing.get().getRole());
      }
      return;
    }

    try {
      User admin =
          userService.createUser(
              properties.fullName(),
              properties.email(),
              properties.phoneNumber(),
              properties.password(),
              Role.ADMIN);
      log.info(
          "Admin bootstrap: created admin account {}. Set ADMIN_BOOTSTRAP_ENABLED=false and remove"
              + " ADMIN_PASSWORD from your configuration.",
          admin.getEmail());
    } catch (ApiException ex) {
      throw new IllegalStateException(
          "Admin bootstrap failed: " + ex.getErrorCode() + " " + ex.getFieldErrors());
    }
  }

  private void validateConfiguration() {
    List<String> problems = new ArrayList<>();
    check(problems, "fullName", properties.fullName(), "ADMIN_FULL_NAME");
    check(problems, "email", properties.email(), "ADMIN_EMAIL");
    check(problems, "phoneNumber", properties.phoneNumber(), "ADMIN_PHONE_NUMBER");
    check(problems, "password", properties.password(), "ADMIN_PASSWORD");
    if (!problems.isEmpty()) {
      throw new IllegalStateException(
          "ADMIN_BOOTSTRAP_ENABLED=true but the admin configuration is invalid: " + problems);
    }
  }

  /** Applies the same rules as public registration (reported without echoing values). */
  private void check(List<String> problems, String property, String value, String envName) {
    for (ConstraintViolation<RegisterRequest> violation :
        validator.validateValue(RegisterRequest.class, property, value)) {
      problems.add(envName + ": " + violation.getMessage());
    }
  }
}
