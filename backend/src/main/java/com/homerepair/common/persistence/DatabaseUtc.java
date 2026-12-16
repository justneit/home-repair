package com.homerepair.common.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

/** Maps MySQL DATETIME columns to UTC explicitly, independently of the JVM and DB session zones. */
public final class DatabaseUtc {
  private DatabaseUtc() {}

  public static LocalDateTime write(Instant instant) {
    return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
  }

  public static Instant read(ResultSet result, String column) throws SQLException {
    var timestamp = result.getObject(column, LocalDateTime.class);
    return timestamp == null ? null : timestamp.toInstant(ZoneOffset.UTC);
  }
}
