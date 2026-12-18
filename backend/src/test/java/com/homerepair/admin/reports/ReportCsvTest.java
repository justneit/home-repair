package com.homerepair.admin.reports;

import static org.assertj.core.api.Assertions.assertThat;

import com.homerepair.admin.reports.ReportModel.Metric;
import com.homerepair.admin.reports.ReportModel.Report;
import com.homerepair.admin.reports.ReportModel.Table;
import com.homerepair.admin.reports.ReportModel.Unit;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReportCsvTest {

  @Test
  void textCellsThatLookLikeFormulasAreNeutralized() {
    assertThat(ReportCsv.cell("=HYPERLINK(\"x\")")).isEqualTo("\"'=HYPERLINK(\"\"x\"\")\"");
    assertThat(ReportCsv.cell("+1")).isEqualTo("'+1");
    assertThat(ReportCsv.cell("-cmd")).isEqualTo("'-cmd");
    assertThat(ReportCsv.cell("@SUM(A1)")).isEqualTo("'@SUM(A1)");
    assertThat(ReportCsv.cell("\tx")).isEqualTo("'\tx");
    assertThat(ReportCsv.cell("Sửa ống nước")).isEqualTo("Sửa ống nước");
    assertThat(ReportCsv.cell("a,b")).isEqualTo("\"a,b\"");
    // Numbers stay numeric, including negative amounts; missing ratios are empty.
    assertThat(ReportCsv.cell(-1500L)).isEqualTo("-1500");
    assertThat(ReportCsv.cell(null)).isEmpty();
  }

  @Test
  void exportHasBomMetricsAndTables() {
    var report =
        new Report(
            "services",
            "Báo cáo",
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
            "DAY",
            List.of(Metric.of("rate", "Tỷ lệ", Unit.PERCENT, null)),
            List.of(),
            List.of(
                new Table(
                    "t",
                    "Bảng",
                    List.of(ReportModel.col("name", "Tên", Unit.TEXT)),
                    List.of(Arrays.<Object>asList("=1+1")))),
            List.of());
    String csv = new String(ReportCsv.write(report), StandardCharsets.UTF_8);
    assertThat(csv).startsWith("\uFEFFBáo cáo\r\n");
    assertThat(csv).contains("Tỷ lệ,,,PERCENT,");
    assertThat(csv).contains("'=1+1");
  }

  @Test
  void zeroDenominatorsGiveNoRate() {
    assertThat(ReportModel.percent(0, 0)).isNull();
    assertThat(ReportModel.percent(1, 3)).isEqualTo(33.3);
    assertThat(AdminReportService.attribution("WORKER_NO_SHOW")).isEqualTo("Thợ");
    assertThat(AdminReportService.attribution("ADMIN_CANCELLED")).isEqualTo("Quản trị viên");
  }
}
