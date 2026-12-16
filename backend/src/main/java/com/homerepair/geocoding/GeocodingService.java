package com.homerepair.geocoding;

import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.geocoding.GeocodingResponses.Place;
import com.homerepair.geocoding.GeocodingResponses.Suggestion;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Address search and pin lookup through Goong, with a per-customer rate limit and a small shared
 * cache. Queries and coordinates are personal data: they are never logged.
 */
@Service
public class GeocodingService {
  private static final Logger log = LoggerFactory.getLogger(GeocodingService.class);
  private static final int LIMIT = 5;
  private static final int CACHE_SIZE = 500;
  private static final Duration CACHE_TTL = Duration.ofMinutes(10);

  private final GoongClient goong;
  private final GoongProperties properties;
  private final Clock clock;
  private final Map<Long, Deque<Instant>> recent = new ConcurrentHashMap<>();
  private final Map<String, Cached> cache =
      new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Cached> eldest) {
          return size() > CACHE_SIZE;
        }
      };

  public GeocodingService(GoongClient goong, GoongProperties properties, Clock clock) {
    this.goong = goong;
    this.properties = properties;
    this.clock = clock;
  }

  public boolean available() {
    return properties.configured();
  }

  public List<Suggestion> search(long user, String query, Double latitude, Double longitude) {
    String text = query.strip().replaceAll("\\s+", " ");
    String location =
        latitude == null || longitude == null
            ? null
            : String.format(Locale.ROOT, "%.3f,%.3f", latitude, longitude);
    return cached(
        "search:" + text.toLowerCase(Locale.ROOT) + "@" + location,
        user,
        () -> {
          var response = goong.autocomplete(text, location, LIMIT);
          if (response == null || response.predictions() == null) return List.<Suggestion>of();
          return response.predictions().stream()
              .filter(p -> notBlank(p.placeId()) && notBlank(p.description()))
              .limit(LIMIT)
              .map(GeocodingService::suggestion)
              .toList();
        });
  }

  public Place place(long user, String placeId) {
    return cached(
        "place:" + placeId,
        user,
        () -> {
          var response = goong.detail(placeId);
          var place = response == null ? null : toPlace(response.result());
          if (place == null) throw new ApiException(ErrorCode.NOT_FOUND);
          return place;
        });
  }

  public String reverse(long user, double latitude, double longitude) {
    return cached(
        String.format(Locale.ROOT, "reverse:%.5f,%.5f", latitude, longitude),
        user,
        () -> {
          var response = goong.reverse(latitude, longitude);
          return response == null || response.results() == null
              ? null
              : response.results().stream()
                  .map(GoongClient.Place::formattedAddress)
                  .filter(GeocodingService::notBlank)
                  .findFirst()
                  .orElse(null);
        });
  }

  @SuppressWarnings("unchecked")
  private <T> T cached(String key, long user, Supplier<T> load) {
    if (!available()) throw new ApiException(ErrorCode.GEOCODING_UNAVAILABLE);
    Instant now = clock.instant();
    synchronized (cache) {
      Cached hit = cache.get(key);
      if (hit != null && hit.expires().isAfter(now)) return (T) hit.value();
    }
    throttle(user, now);
    T value;
    try {
      value = load.get();
    } catch (ApiException e) {
      throw e;
    } catch (RuntimeException e) {
      // The exception message can contain the request URL with the API key and the query.
      log.warn("Goong lookup failed: {}", e.getClass().getSimpleName());
      throw new ApiException(ErrorCode.GEOCODING_UNAVAILABLE);
    }
    if (value == null) throw new ApiException(ErrorCode.NOT_FOUND);
    synchronized (cache) {
      cache.put(key, new Cached(value, now.plus(CACHE_TTL)));
    }
    return value;
  }

  private void throttle(long user, Instant now) {
    Instant windowStart = now.minusSeconds(60);
    Deque<Instant> calls = recent.computeIfAbsent(user, id -> new ArrayDeque<>());
    synchronized (calls) {
      while (!calls.isEmpty() && !calls.peekFirst().isAfter(windowStart)) calls.pollFirst();
      if (calls.size() >= properties.requestsPerMinute()) {
        throw new ApiException(ErrorCode.GEOCODING_RATE_LIMITED);
      }
      calls.addLast(now);
    }
  }

  private static Suggestion suggestion(GoongClient.Prediction prediction) {
    var formatting = prediction.formatting();
    String title =
        formatting != null && notBlank(formatting.mainText())
            ? formatting.mainText()
            : prediction.description();
    String subtitle = formatting == null ? null : formatting.secondaryText();
    return new Suggestion(
        prediction.placeId(),
        title,
        notBlank(subtitle) ? subtitle : null,
        prediction.description());
  }

  private static Place toPlace(GoongClient.Place place) {
    if (place == null || place.geometry() == null || place.geometry().location() == null) {
      return null;
    }
    Double lat = place.geometry().location().lat();
    Double lng = place.geometry().location().lng();
    if (lat == null || lng == null || Math.abs(lat) > 90 || Math.abs(lng) > 180) return null;
    String name =
        Objects.requireNonNullElse(
            notBlank(place.formattedAddress()) ? place.formattedAddress() : place.name(), "");
    return new Place(lat, lng, name);
  }

  private static boolean notBlank(String value) {
    return value != null && !value.isBlank();
  }

  private record Cached(Object value, Instant expires) {}
}
