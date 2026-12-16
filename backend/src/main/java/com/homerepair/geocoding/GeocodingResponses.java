package com.homerepair.geocoding;

/** Address lookup results returned to the browser. */
public final class GeocodingResponses {
  private GeocodingResponses() {}

  public record Status(boolean available) {}

  /** A search match without coordinates; resolve it with {@code GET /place?id=}. */
  public record Suggestion(String id, String title, String subtitle, String description) {}

  public record Place(double latitude, double longitude, String name) {}

  public record Address(String name) {}
}
