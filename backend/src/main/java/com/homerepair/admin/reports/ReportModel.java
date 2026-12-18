package com.homerepair.admin.reports;

import java.time.LocalDate;
import java.util.List;

/**
 * Generic report shape shared by the API and the export: headline metrics, time series and tables.
 * Values are real aggregates; a ratio whose denominator is zero is {@code null} (shown as "—"),
 * never 0.
 */
public final class ReportModel {

  private ReportModel() {}

  /** Units tell the client how to format a number. */
  public enum Unit {
    COUNT,
    VND,
    PERCENT,
    HOURS,
    RATING,
    TEXT
  }

  public record Metric(
      String key, String label, Unit unit, Number value, Number previous, String note) {

    public static Metric of(String key, String label, Unit unit, Number value) {
      return new Metric(key, label, unit, value, null, null);
    }

    public Metric compare(Number previousValue) {
      return new Metric(key, label, unit, value, previousValue, note);
    }

    public Metric note(String text) {
      return new Metric(key, label, unit, value, previous, text);
    }
  }

  public record Line(String key, String label, List<Number> values) {}

  public record Series(
      String key, String title, Unit unit, List<String> labels, List<Line> lines) {}

  public record Column(String key, String label, Unit unit) {}

  public record Table(String key, String title, List<Column> columns, List<List<Object>> rows) {}

  public record Report(
      String kind,
      String title,
      LocalDate from,
      LocalDate to,
      String granularity,
      List<Metric> metrics,
      List<Series> series,
      List<Table> tables,
      List<String> notes) {}

  static Column col(String key, String label, Unit unit) {
    return new Column(key, label, unit);
  }

  /** Percentage with one decimal, or {@code null} when the denominator is zero. */
  static Double percent(long part, long whole) {
    if (whole <= 0) return null;
    return Math.round(part * 1000.0 / whole) / 10.0;
  }

  static Double round1(Double value) {
    return value == null ? null : Math.round(value * 10.0) / 10.0;
  }

  static Double round2(Double value) {
    return value == null ? null : Math.round(value * 100.0) / 100.0;
  }
}
