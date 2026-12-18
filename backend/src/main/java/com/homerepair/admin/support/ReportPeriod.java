package com.homerepair.admin.support;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/**
 * A reporting period of whole Vietnam calendar days: {@code from} and {@code to} are inclusive
 * dates; the instants are {@code [start, end)} in UTC. All report and dashboard figures use these
 * boundaries: an event belongs to the day it happened in Vietnam time (UTC+7).
 */
public record ReportPeriod(LocalDate from, LocalDate to, Instant start, Instant end) {

  public static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

  /** The longest period a report may cover (about three years). */
  public static final int MAX_DAYS = 1_100;

  /** Bucket size of a time series. */
  public enum Granularity {
    DAY,
    MONTH,
    YEAR;

    /** MySQL DATE_FORMAT pattern of a bucket label. */
    public String sqlFormat() {
      return switch (this) {
        case DAY -> "%Y-%m-%d";
        case MONTH -> "%Y-%m";
        case YEAR -> "%Y";
      };
    }
  }

  public static ReportPeriod of(LocalDate from, LocalDate to, Clock clock, int defaultDays) {
    LocalDate today = LocalDate.now(clock.withZone(VIETNAM));
    LocalDate end = to == null ? today : to;
    LocalDate begin = from == null ? end.minusDays(defaultDays - 1L) : from;
    if (begin.isAfter(end)) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("from", "Ngày bắt đầu phải trước ngày kết thúc."));
    }
    if (ChronoUnit.DAYS.between(begin, end) + 1 > MAX_DAYS) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("to", "Khoảng thời gian tối đa " + MAX_DAYS + " ngày."));
    }
    if (end.isAfter(today.plusDays(1))) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("to", "Ngày kết thúc không được ở tương lai."));
    }
    return new ReportPeriod(
        begin,
        end,
        begin.atStartOfDay(VIETNAM).toInstant(),
        end.plusDays(1).atStartOfDay(VIETNAM).toInstant());
  }

  public long days() {
    return ChronoUnit.DAYS.between(from, to) + 1;
  }

  /** The period of equal length immediately before this one (period-over-period comparison). */
  public ReportPeriod previous() {
    LocalDate prevTo = from.minusDays(1);
    LocalDate prevFrom = prevTo.minusDays(days() - 1);
    return new ReportPeriod(
        prevFrom,
        prevTo,
        prevFrom.atStartOfDay(VIETNAM).toInstant(),
        from.atStartOfDay(VIETNAM).toInstant());
  }

  /** Default bucket size: days up to ~2 months, months up to ~3 years. */
  public Granularity defaultGranularity() {
    return days() <= 62 ? Granularity.DAY : Granularity.MONTH;
  }

  /** Database value (UTC) of the start. */
  public LocalDateTime startUtc() {
    return LocalDateTime.ofInstant(start, ZoneOffset.UTC);
  }

  public LocalDateTime endUtc() {
    return LocalDateTime.ofInstant(end, ZoneOffset.UTC);
  }

  /** Parses an optional granularity parameter. */
  public Granularity granularity(String value) {
    if (value == null || value.isBlank()) return defaultGranularity();
    try {
      return Granularity.valueOf(value.strip().toUpperCase(java.util.Locale.ROOT));
    } catch (IllegalArgumentException ex) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR, Map.of("granularity", "Chọn ngày, tháng hoặc năm."));
    }
  }
}
