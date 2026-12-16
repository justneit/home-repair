package com.homerepair.geocoding;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.geocoding.GeocodingResponses.Address;
import com.homerepair.geocoding.GeocodingResponses.Place;
import com.homerepair.geocoding.GeocodingResponses.Status;
import com.homerepair.geocoding.GeocodingResponses.Suggestion;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Address search for the customer's address pin, proxied to Goong so the API key stays here. */
@RestController
@RequestMapping("/api/v1/customer/geocoding")
@SecurityRequirement(name = "bearerAuth")
public class GeocodingController {
  private final GeocodingService geocoding;

  public GeocodingController(GeocodingService geocoding) {
    this.geocoding = geocoding;
  }

  @GetMapping
  @Operation(summary = "Whether address search is configured")
  public Status status() {
    return new Status(geocoding.available());
  }

  @GetMapping("/search")
  @Operation(summary = "Address suggestions for a typed query (no coordinates)")
  public List<Suggestion> search(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam(name = "q", required = false) String query,
      @RequestParam(required = false) Double latitude,
      @RequestParam(required = false) Double longitude) {
    String text = query == null ? "" : query.strip();
    if (text.length() < 3 || text.length() > 200) invalid("q");
    boolean bias = latitude != null && longitude != null && valid(latitude, longitude);
    return geocoding.search(principal.id(), text, bias ? latitude : null, bias ? longitude : null);
  }

  @GetMapping("/place")
  @Operation(summary = "Coordinates of a suggestion")
  public Place place(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam(required = false) String id) {
    if (id == null || id.isBlank() || id.length() > 512) invalid("id");
    return geocoding.place(principal.id(), id);
  }

  @GetMapping("/reverse")
  @Operation(summary = "Address of a pinned point")
  public Address reverse(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @RequestParam(required = false) Double latitude,
      @RequestParam(required = false) Double longitude) {
    if (latitude == null || longitude == null || !valid(latitude, longitude)) {
      invalid("latitude");
    }
    return new Address(geocoding.reverse(principal.id(), latitude, longitude));
  }

  private static boolean valid(double latitude, double longitude) {
    return Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180;
  }

  private static void invalid(String field) {
    throw new ApiException(ErrorCode.VALIDATION_ERROR, Map.of(field, "Invalid value"));
  }
}
