package com.homerepair.admin.reports;

import com.homerepair.admin.support.AdminAccess;
import com.homerepair.audit.AdminAudit;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Dashboard, reports and report exports (administrators only). */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminReportController {

  private final AdminReportService reports;
  private final AdminDashboardService dashboard;
  private final AdminAccess access;
  private final AdminAudit audit;

  public AdminReportController(
      AdminReportService reports,
      AdminDashboardService dashboard,
      AdminAccess access,
      AdminAudit audit) {
    this.reports = reports;
    this.dashboard = dashboard;
    this.access = access;
    this.audit = audit;
  }

  @GetMapping("/dashboard")
  @Operation(summary = "Overview KPIs for a period, compared with the previous period")
  public AdminDashboardService.Dashboard dashboard(
      @AuthenticationPrincipal AuthenticatedUser p,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
    access.require(p);
    return dashboard.dashboard(reports.period(from, to));
  }

  @GetMapping("/reports/{kind}")
  public ReportModel.Report report(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable String kind,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String granularity,
      @RequestParam(required = false) Long categoryId,
      @RequestParam(required = false) String province,
      @RequestParam(required = false) String status) {
    access.require(p);
    var period = reports.period(from, to);
    return reports.report(
        kind,
        period,
        period.granularity(granularity),
        reports.filters(categoryId, blank(province), blank(status)));
  }

  @GetMapping("/reports/{kind}/export")
  @Operation(
      summary = "CSV export of a report (UTF-8 with BOM, formula-safe); the export is audited")
  public ResponseEntity<byte[]> export(
      @AuthenticationPrincipal AuthenticatedUser p,
      @PathVariable String kind,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
      @RequestParam(required = false) String granularity,
      @RequestParam(required = false) Long categoryId,
      @RequestParam(required = false) String province,
      @RequestParam(required = false) String status) {
    var admin = access.require(p);
    var period = reports.period(from, to);
    var filters = reports.filters(categoryId, blank(province), blank(status));
    var report = reports.report(kind, period, period.granularity(granularity), filters);
    byte[] body = ReportCsv.write(report);
    audit.record(
        AdminAudit.Entry.of(
                admin.getId(), "REPORT_EXPORTED", AdminAudit.Category.EVIDENCE, "REPORT", null)
            .change(
                null,
                "kind=%s, from=%s, to=%s, category=%s, province=%s, status=%s"
                    .formatted(kind, period.from(), period.to(), categoryId, province, status)));
    String filename = "homivo-%s-%s-%s.csv".formatted(kind, period.from(), period.to());
    return ResponseEntity.ok()
        .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(filename).build().toString())
        .cacheControl(CacheControl.noStore().cachePrivate())
        .header("X-Content-Type-Options", "nosniff")
        .body(body);
  }

  private static String blank(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
