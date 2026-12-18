package com.homerepair.settings;

import com.homerepair.admin.support.AdminAccess;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Operational settings (review windows, chat retention and limits, dispute periods). Financial
 * policy values are managed through {@code /api/v1/admin/finance/policy}. Credentials and
 * infrastructure configuration are never exposed here.
 */
@RestController
@RequestMapping("/api/v1/admin/settings")
public class SystemSettingsController {

  private final SystemSettings settings;
  private final AdminAccess access;

  public SystemSettingsController(SystemSettings settings, AdminAccess access) {
    this.settings = settings;
    this.access = access;
  }

  @GetMapping
  public List<SystemSettings.SettingView> list(@AuthenticationPrincipal AuthenticatedUser p) {
    access.require(p);
    return settings.list();
  }

  @PutMapping("/{key}")
  @Operation(
      summary = "Change one setting",
      description =
          "Requires the version that was read (409 SETTINGS_CONFLICT otherwise) and a reason."
              + " Effective immediately for new records; see the lenient rule for retention.")
  public SystemSettings.SettingView change(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable String key,
      @RequestBody SystemSettings.Change body) {
    var admin = access.require(p);
    return settings.change(admin.getId(), key, body);
  }

  @GetMapping("/history")
  public List<SystemSettings.ChangeRow> history(
      @AuthenticationPrincipal AuthenticatedUser p, @RequestParam(required = false) String key) {
    access.require(p);
    return settings.history(key);
  }
}
