package com.homerepair.admin.users;

import com.homerepair.admin.support.AdminAccess;
import com.homerepair.common.response.PageResponse;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Customer and worker accounts (ADMIN). There is no delete, password or role endpoint. */
@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

  private final AdminUserService users;
  private final AdminAccess access;

  public AdminUserController(AdminUserService users, AdminAccess access) {
    this.users = users;
    this.access = access;
  }

  @GetMapping
  @Operation(summary = "Search customers and workers")
  public PageResponse<AdminUserService.UserRow> search(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String role,
      @RequestParam(required = false) String status,
      @RequestParam(required = false) String verification,
      @RequestParam(required = false) String availability,
      @RequestParam(defaultValue = "false") boolean debtOnly,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate registeredFrom,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate registeredTo,
      @RequestParam(required = false) String sort,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    access.require(p);
    return users.search(
        q,
        blank(role),
        blank(status),
        blank(verification),
        blank(availability),
        debtOnly,
        registeredFrom,
        registeredTo,
        sort,
        page,
        size);
  }

  @GetMapping("/{id}")
  public AdminUserService.UserDetail detail(
      @AuthenticationPrincipal AuthenticatedUser p, @PathVariable long id) {
    access.require(p);
    return users.detail(id);
  }

  @PostMapping("/{id}/suspend")
  @Operation(
      summary = "Suspend an account",
      description =
          "Ends the user's sessions and blocks sign-in. Bookings and financial obligations are"
              + " kept and must be resolved through their workflows.")
  public AdminUserService.UserDetail suspend(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody AdminUserService.Decision body) {
    return users.suspend(access.require(p).getId(), id, body);
  }

  @PostMapping("/{id}/restore")
  public AdminUserService.UserDetail restore(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody AdminUserService.Decision body) {
    return users.restore(access.require(p).getId(), id, body);
  }

  @PostMapping("/{id}/warnings")
  public AdminUserService.UserDetail warn(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable long id,
      @RequestBody AdminUserService.Decision body) {
    return users.warn(access.require(p).getId(), id, body);
  }

  static String blank(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
