package com.homerepair.worker.dto;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Validated application fields shared by registration and resubmission. */
public record ApplicationData(
    String fullName,
    List<Long> serviceCategoryIds,
    int yearsOfExperience,
    String introduction,
    List<String> serviceAreas,
    LocalDate dateOfBirth,
    String residentialAddress) {

  /** Trims entries, collapses whitespace and drops case-insensitive duplicates (keeps order). */
  static List<String> normalizeAreas(List<String> areas) {
    if (areas == null) {
      return null;
    }
    Map<String, String> unique = new LinkedHashMap<>();
    for (String area : areas) {
      String value = area == null ? "" : area.trim().replaceAll("\\s+", " ");
      unique.putIfAbsent(value.toLowerCase(Locale.ROOT), value);
    }
    return new ArrayList<>(unique.values());
  }
}
