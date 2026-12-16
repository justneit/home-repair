package com.homerepair.geocoding;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.net.http.HttpClient;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Minimal Goong REST client (Place AutoComplete, Place Detail, reverse Geocode). Request URLs carry
 * the API key, so callers must never log exceptions thrown here with their message.
 */
@Component
class GoongClient {
  private final RestClient http;
  private final String apiKey;

  @Autowired
  GoongClient(GoongProperties properties) {
    this(properties, RestClient.builder().requestFactory(requestFactory(properties)));
  }

  /** For tests: the builder already carries its request factory. */
  GoongClient(GoongProperties properties, RestClient.Builder builder) {
    this.http = builder.baseUrl(properties.baseUrl()).build();
    this.apiKey = properties.apiKey();
  }

  private static JdkClientHttpRequestFactory requestFactory(GoongProperties properties) {
    var jdk = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    var factory = new JdkClientHttpRequestFactory(jdk);
    factory.setReadTimeout(properties.timeout());
    return factory;
  }

  AutoComplete autocomplete(String input, String location, int limit) {
    return http.get()
        .uri(uri -> {
          uri.path("/Place/AutoComplete")
              .queryParam("api_key", apiKey)
              .queryParam("input", "{input}")
              .queryParam("limit", limit);
          if (location != null) uri.queryParam("location", location).queryParam("radius", 50);
          return uri.build(input);
        })
        .retrieve()
        .body(AutoComplete.class);
  }

  PlaceDetail detail(String placeId) {
    return http.get()
        .uri(uri ->
            uri.path("/Place/Detail")
                .queryParam("api_key", apiKey)
                .queryParam("place_id", "{id}")
                .build(placeId))
        .retrieve()
        .body(PlaceDetail.class);
  }

  Reverse reverse(double latitude, double longitude) {
    String latlng = String.format(Locale.ROOT, "%.6f,%.6f", latitude, longitude);
    return http.get()
        .uri(uri ->
            uri.path("/Geocode").queryParam("api_key", apiKey).queryParam("latlng", latlng).build())
        .retrieve()
        .body(Reverse.class);
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record AutoComplete(List<Prediction> predictions, String status) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Prediction(
      String description,
      @JsonProperty("place_id") String placeId,
      @JsonProperty("structured_formatting") Formatting formatting) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Formatting(
      @JsonProperty("main_text") String mainText,
      @JsonProperty("secondary_text") String secondaryText) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record PlaceDetail(Place result, String status) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Reverse(List<Place> results, String status) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Place(
      String name, @JsonProperty("formatted_address") String formattedAddress, Geometry geometry) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Geometry(Location location) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Location(Double lat, Double lng) {}
}
