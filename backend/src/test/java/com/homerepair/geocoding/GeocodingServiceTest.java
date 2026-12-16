package com.homerepair.geocoding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.geocoding.GeocodingResponses.Place;
import com.homerepair.geocoding.GeocodingResponses.Suggestion;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GeocodingServiceTest {
  private static final String BASE = "https://goong.test";
  private final Clock clock = Clock.fixed(Instant.parse("2026-12-05T08:00:00Z"), ZoneOffset.UTC);
  private MockRestServiceServer server;
  private GeocodingService service;

  @BeforeEach
  void setUp() {
    service = service(new GoongProperties("secret-key", BASE, Duration.ofSeconds(2), 2));
  }

  private GeocodingService service(GoongProperties properties) {
    RestClient.Builder builder = RestClient.builder();
    server = MockRestServiceServer.bindTo(builder).build();
    return new GeocodingService(new GoongClient(properties, builder), properties, clock);
  }

  @Test
  void searchesSuggestionsAndCachesThem() {
    server
        .expect(
            ExpectedCount.once(),
            requestTo(org.hamcrest.Matchers.startsWith(BASE + "/Place/AutoComplete")))
        .andExpect(method(HttpMethod.GET))
        .andExpect(queryParam("api_key", "secret-key"))
        .andExpect(queryParam("input", "362%20T%C3%B4n%20%C4%90%E1%BB%A9c%20Th%E1%BA%AFng"))
        .andExpect(queryParam("location", "16.070,108.220"))
        .andRespond(
            withSuccess(
                """
                {"status":"OK","predictions":[
                  {"description":"362 Tôn Đức Thắng, Hòa Khánh, Đà Nẵng","place_id":"p1",
                   "structured_formatting":{"main_text":"362 Tôn Đức Thắng",
                     "secondary_text":"Hòa Khánh, Đà Nẵng"},"compound":{"province":"Đà Nẵng"}},
                  {"description":"","place_id":"skip"}
                ]}
                """,
                MediaType.APPLICATION_JSON));

    var first = service.search(1, "  362   Tôn Đức Thắng ", 16.07, 108.22);
    var second = service.search(1, "362 tôn đức thắng", 16.07, 108.22);

    assertThat(first)
        .containsExactly(
            new Suggestion(
                "p1",
                "362 Tôn Đức Thắng",
                "Hòa Khánh, Đà Nẵng",
                "362 Tôn Đức Thắng, Hòa Khánh, Đà Nẵng"));
    assertThat(second).isEqualTo(first);
    server.verify();
  }

  @Test
  void resolvesPlaceCoordinatesAndReverseAddress() {
    server
        .expect(requestTo(org.hamcrest.Matchers.startsWith(BASE + "/Place/Detail")))
        .andExpect(queryParam("place_id", "a%2Fb%3D%3D"))
        .andRespond(
            withSuccess(
                """
                {"status":"OK","result":{"place_id":"a/b==","name":"362 Tôn Đức Thắng",
                 "formatted_address":"362 Tôn Đức Thắng, Hòa Khánh, Đà Nẵng",
                 "geometry":{"location":{"lat":16.0731,"lng":108.1502}}}}
                """,
                MediaType.APPLICATION_JSON));
    server
        .expect(requestTo(org.hamcrest.Matchers.startsWith(BASE + "/Geocode")))
        .andExpect(queryParam("latlng", "16.073100,108.150200"))
        .andRespond(
            withSuccess(
                """
                {"status":"OK","results":[{"formatted_address":"Hòa Khánh, Đà Nẵng",
                 "geometry":{"location":{"lat":16.07,"lng":108.15}}}]}
                """,
                MediaType.APPLICATION_JSON));

    assertThat(service.place(1, "a/b=="))
        .isEqualTo(new Place(16.0731, 108.1502, "362 Tôn Đức Thắng, Hòa Khánh, Đà Nẵng"));
    assertThat(service.reverse(1, 16.0731, 108.1502)).isEqualTo("Hòa Khánh, Đà Nẵng");
    server.verify();
  }

  @Test
  void limitsRequestsPerCustomer() {
    server
        .expect(ExpectedCount.times(2), requestTo(org.hamcrest.Matchers.startsWith(BASE)))
        .andRespond(withSuccess("{\"predictions\":[]}", MediaType.APPLICATION_JSON));

    service.search(1, "abc", null, null);
    service.search(1, "abcd", null, null);

    assertThatThrownBy(() -> service.search(1, "abcde", null, null))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.GEOCODING_RATE_LIMITED));
    server.verify();
  }

  @Test
  void hidesProviderFailuresAndMissingConfiguration() {
    server.expect(requestTo(org.hamcrest.Matchers.startsWith(BASE))).andRespond(withServerError());

    assertThatThrownBy(() -> service.search(1, "abc", null, null))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.GEOCODING_UNAVAILABLE));

    var unconfigured = service(new GoongProperties("", BASE, null, 0));
    assertThat(unconfigured.available()).isFalse();
    assertThatThrownBy(() -> unconfigured.search(1, "abc", null, null))
        .isInstanceOfSatisfying(
            ApiException.class,
            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.GEOCODING_UNAVAILABLE));
  }
}
