package com.homerepair.quotation.service;

/** Free-text search helpers shared by worker-facing lists. */
public final class Searches {

  private Searches() {}

  /**
   * A LIKE pattern with {@code \} escapes for a free-text query, or {@code null} if blank. The
   * column collation makes matching case- and accent-insensitive.
   */
  public static String likePattern(String query) {
    if (query == null || query.isBlank()) {
      return null;
    }
    String trimmed = query.strip().replaceAll("\\s+", " ");
    if (trimmed.length() > 100) {
      trimmed = trimmed.substring(0, 100);
    }
    return "%" + trimmed.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
  }
}
