package com.homerepair.audit;

import com.homerepair.admin.support.AdminAccess;
import com.homerepair.admin.support.ReportPeriod;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.common.persistence.DatabaseUtc;
import com.homerepair.common.response.PageResponse;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only access to the central audit log. Records cannot be changed or deleted. */
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
public class AdminAuditController {

  public record AuditRow(
      long id,
      Long adminId,
      String adminName,
      String action,
      String category,
      String resourceType,
      Long resourceId,
      String reason,
      String before,
      String after,
      String outcome,
      String source,
      Instant createdAt) {}

  public record Facets(
      List<String> actions, List<String> resourceTypes, List<AdminOption> admins) {}

  public record AdminOption(long id, String name) {}

  private static final String FROM =
      """
      FROM admin_audit_logs a LEFT JOIN users u ON u.id = a.admin_id
      WHERE (:category IS NULL OR a.category = :category)
        AND (:action IS NULL OR a.action = :action)
        AND (:resourceType IS NULL OR a.resource_type = :resourceType)
        AND (:resourceId IS NULL OR a.resource_id = :resourceId)
        AND (:adminId IS NULL OR a.admin_id = :adminId)
        AND a.created_at >= :start AND a.created_at < :end
        AND (:q IS NULL OR a.reason LIKE :q OR a.action LIKE :q OR u.full_name LIKE :q
             OR a.after_value LIKE :q OR a.before_value LIKE :q)
      """;

  private final JdbcClient db;
  private final AdminAccess access;
  private final Clock clock;

  public AdminAuditController(JdbcClient db, AdminAccess access, Clock clock) {
    this.db = db;
    this.access = access;
    this.clock = clock;
  }

  @GetMapping
  @Transactional(readOnly = true)
  @Operation(summary = "Search the administrative audit log (newest first)")
  public PageResponse<AuditRow> list(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String action,
      @RequestParam(required = false) String resourceType,
      @RequestParam(required = false) Long resourceId,
      @RequestParam(required = false) Long adminId,
      @RequestParam(required = false) String q,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "25") int size) {
    access.require(principal);
    if (page < 0 || page > 10_000 || size < 1 || size > 100) {
      throw new ApiException(ErrorCode.VALIDATION_ERROR);
    }
    if (category != null && !category.isBlank()) {
      try {
        AdminAudit.Category.valueOf(category);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(ErrorCode.VALIDATION_ERROR);
      }
    }
    ReportPeriod period = ReportPeriod.of(from, to, clock, 365);
    String pattern = like(q);
    long total =
        bind(db.sql("SELECT COUNT(*) " + FROM), category, action, resourceType, resourceId, adminId)
            .param("q", pattern)
            .param("start", DatabaseUtc.write(period.start()))
            .param("end", DatabaseUtc.write(period.end()))
            .query(Long.class)
            .single();
    var items =
        bind(
                db.sql(
                    "SELECT a.*, u.full_name "
                        + FROM
                        + " ORDER BY a.created_at DESC, a.id DESC LIMIT :limit OFFSET :offset"),
                category,
                action,
                resourceType,
                resourceId,
                adminId)
            .param("q", pattern)
            .param("start", DatabaseUtc.write(period.start()))
            .param("end", DatabaseUtc.write(period.end()))
            .param("limit", size)
            .param("offset", (long) page * size)
            .query(AdminAuditController::row)
            .list();
    return new PageResponse<>(items, page, size, total, (int) ((total + size - 1) / size));
  }

  @GetMapping("/{id}")
  @Transactional(readOnly = true)
  public AuditRow get(@AuthenticationPrincipal AuthenticatedUser principal, @PathVariable long id) {
    access.require(principal);
    return db.sql(
            "SELECT a.*, u.full_name FROM admin_audit_logs a LEFT JOIN users u ON u.id = a.admin_id WHERE a.id = ?")
        .param(id)
        .query(AdminAuditController::row)
        .optional()
        .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND));
  }

  @GetMapping("/facets")
  @Transactional(readOnly = true)
  @Operation(summary = "Filter values present in the log")
  public Facets facets(@AuthenticationPrincipal AuthenticatedUser principal) {
    access.require(principal);
    return new Facets(
        db.sql("SELECT DISTINCT action FROM admin_audit_logs ORDER BY action LIMIT 300")
            .query(String.class)
            .list(),
        db.sql("SELECT DISTINCT resource_type FROM admin_audit_logs ORDER BY resource_type")
            .query(String.class)
            .list(),
        db.sql("SELECT id, full_name FROM users WHERE role = 'ADMIN' ORDER BY full_name")
            .query((rs, n) -> new AdminOption(rs.getLong(1), rs.getString(2)))
            .list());
  }

  private static JdbcClient.StatementSpec bind(
      JdbcClient.StatementSpec spec,
      String category,
      String action,
      String resourceType,
      Long resourceId,
      Long adminId) {
    return spec.param("category", blank(category))
        .param("action", blank(action))
        .param("resourceType", blank(resourceType))
        .param("resourceId", resourceId)
        .param("adminId", adminId);
  }

  static String like(String q) {
    if (q == null || q.isBlank()) return null;
    String trimmed = q.strip();
    if (trimmed.length() > 100) trimmed = trimmed.substring(0, 100);
    return "%" + trimmed.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }

  private static String blank(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static AuditRow row(ResultSet rs, int n) throws SQLException {
    return new AuditRow(
        rs.getLong("id"),
        rs.getObject("admin_id", Long.class),
        rs.getString("full_name"),
        rs.getString("action"),
        rs.getString("category"),
        rs.getString("resource_type"),
        rs.getObject("resource_id", Long.class),
        rs.getString("reason"),
        rs.getString("before_value"),
        rs.getString("after_value"),
        rs.getString("outcome"),
        rs.getString("source"),
        DatabaseUtc.read(rs, "created_at"));
  }
}
