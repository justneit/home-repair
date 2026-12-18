package com.homerepair.admin.reports;

import com.homerepair.admin.reports.ReportModel.Report;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * CSV export of a report (UTF-8 with BOM so spreadsheet applications detect Vietnamese text). Every
 * text cell is protected against spreadsheet formula injection: a value that starts with {@code = +
 * - @}, a tab or a carriage return is prefixed with an apostrophe. Numbers are written as plain
 * numbers (negative amounts stay numeric).
 */
public final class ReportCsv {

  private ReportCsv() {}

  public static byte[] write(Report report) {
    var out = new StringBuilder("\uFEFF");
    row(out, List.of(report.title()));
    row(out, List.of("Từ ngày", report.from().toString(), "Đến ngày", report.to().toString()));
    out.append("\r\n");
    row(out, List.of("Chỉ số", "Giá trị", "Kỳ trước", "Đơn vị", "Ghi chú"));
    for (var m : report.metrics()) {
      row(
          out,
          java.util.Arrays.asList(m.label(), m.value(), m.previous(), m.unit().name(), m.note()));
    }
    for (var s : report.series()) {
      out.append("\r\n");
      row(out, List.of(s.title()));
      var header = new java.util.ArrayList<Object>();
      header.add("Kỳ");
      s.lines().forEach(l -> header.add(l.label()));
      row(out, header);
      for (int i = 0; i < s.labels().size(); i++) {
        var line = new java.util.ArrayList<Object>();
        line.add(s.labels().get(i));
        for (var l : s.lines()) line.add(l.values().get(i));
        row(out, line);
      }
    }
    for (var t : report.tables()) {
      out.append("\r\n");
      row(out, List.of(t.title()));
      row(out, t.columns().stream().map(c -> (Object) c.label()).toList());
      for (var r : t.rows()) row(out, r);
    }
    if (!report.notes().isEmpty()) {
      out.append("\r\n");
      for (String note : report.notes()) row(out, List.of(note));
    }
    return out.toString().getBytes(StandardCharsets.UTF_8);
  }

  private static void row(StringBuilder out, List<?> cells) {
    for (int i = 0; i < cells.size(); i++) {
      if (i > 0) out.append(',');
      out.append(cell(cells.get(i)));
    }
    out.append("\r\n");
  }

  static String cell(Object value) {
    if (value == null) return "";
    if (value instanceof Number n) return n.toString();
    String text = value.toString();
    if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) text = "'" + text;
    if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
      text = "\"" + text.replace("\"", "\"\"") + "\"";
    }
    return text;
  }
}
