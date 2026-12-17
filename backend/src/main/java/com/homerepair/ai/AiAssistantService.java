package com.homerepair.ai;

import com.homerepair.ai.AiDtos.AnalyzeRequest;
import com.homerepair.ai.AiDtos.AnalyzeResponse;
import com.homerepair.ai.AiDtos.CategoryMatch;
import com.homerepair.ai.AiDtos.EvaluatePriceRequest;
import com.homerepair.ai.AiDtos.EvaluatePriceResponse;
import com.homerepair.common.exception.ApiException;
import com.homerepair.common.exception.ErrorCode;
import com.homerepair.servicecategory.dto.ServiceCategoryResponse;
import com.homerepair.servicecategory.service.ServiceCategoryService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Coordinates local AI predictions with active database service categories, per-user rate limiting,
 * and graceful fallback when the Python service is offline.
 */
@Service
public class AiAssistantService {
  private static final Logger log = LoggerFactory.getLogger(AiAssistantService.class);
  private static final Duration WINDOW = Duration.ofMinutes(1);

  private final AiServiceClient client;
  private final AiProperties properties;
  private final ServiceCategoryService categoryService;
  private final Clock clock;
  private final Map<Long, Deque<Instant>> recent = new ConcurrentHashMap<>();

  public AiAssistantService(
      AiServiceClient client,
      AiProperties properties,
      ServiceCategoryService categoryService,
      Clock clock) {
    this.client = client;
    this.properties = properties;
    this.categoryService = categoryService;
    this.clock = clock;
  }

  public boolean isAvailable() {
    if (!properties.isEnabled()) {
      return false;
    }
    try {
      var health = client.health();
      return health != null && "UP".equalsIgnoreCase(health.status());
    } catch (RuntimeException ex) {
      log.debug("Local AI service health check unavailable: {}", ex.getClass().getSimpleName());
      return false;
    }
  }

  public AnalyzeResponse analyze(long userId, AnalyzeRequest request) {
    if (!properties.isEnabled()) {
      return AnalyzeResponse.unavailable();
    }
    String text = normalizeInput(request.description());
    throttle(userId, clock.instant());

    List<ServiceCategoryResponse> activeCategories = categoryService.listActive();
    Map<String, ServiceCategoryResponse> byNormalizedName =
        activeCategories.stream()
            .collect(
                Collectors.toMap(
                    cat -> normalizeKey(cat.name()), cat -> cat, (first, second) -> first));

    String selectedName = resolveCategoryName(activeCategories, request.selectedCategoryId());

    try {
      var raw = client.predict(text, selectedName);
      if (raw == null || raw.suggestedCategoryName() == null) {
        return AnalyzeResponse.unavailable();
      }
      ServiceCategoryResponse matchedTop =
          byNormalizedName.get(normalizeKey(raw.suggestedCategoryName()));

      List<CategoryMatch> alternatives =
          raw.alternatives() == null
              ? List.of()
              : raw.alternatives().stream()
                  .map(alt -> {
                    ServiceCategoryResponse matched =
                        byNormalizedName.get(normalizeKey(alt.categoryName()));
                    return new CategoryMatch(
                        matched != null ? matched.id() : null,
                        matched != null ? matched.name() : alt.categoryName(),
                        alt.confidence());
                  })
                  .toList();

      return new AnalyzeResponse(
          true,
          matchedTop != null ? matchedTop.id() : null,
          matchedTop != null ? matchedTop.name() : raw.suggestedCategoryName(),
          raw.confidence(),
          alternatives,
          raw.urgency(),
          raw.urgencyConfidence(),
          raw.safetyAdvice(),
          raw.estimatedPriceMin(),
          raw.estimatedPriceMax(),
          raw.modelVersion());
    } catch (RuntimeException ex) {
      log.warn("Local AI analyze call failed: {}", ex.getClass().getSimpleName());
      return AnalyzeResponse.unavailable();
    }
  }

  public EvaluatePriceResponse evaluatePrice(long userId, EvaluatePriceRequest request) {
    if (!properties.isEnabled()) {
      return EvaluatePriceResponse.unavailable(request.quotedPrice());
    }
    String text = normalizeInput(request.description());
    throttle(userId, clock.instant());

    List<ServiceCategoryResponse> activeCategories = categoryService.listActive();
    String categoryName = resolveCategoryName(activeCategories, request.categoryId());

    try {
      var raw = client.evaluatePrice(text, categoryName, request.quotedPrice());
      if (raw == null || raw.level() == null) {
        return EvaluatePriceResponse.unavailable(request.quotedPrice());
      }
      return new EvaluatePriceResponse(
          true,
          raw.level(),
          raw.estimatedPriceMin(),
          raw.estimatedPriceMax(),
          raw.quotedPrice(),
          raw.summary());
    } catch (RuntimeException ex) {
      log.warn("Local AI evaluate-price call failed: {}", ex.getClass().getSimpleName());
      return EvaluatePriceResponse.unavailable(request.quotedPrice());
    }
  }

  private String normalizeInput(String description) {
    String cleaned = description == null ? "" : description.strip().replaceAll("\\s+", " ");
    if (cleaned.length() < 5 || cleaned.length() > 2000) {
      throw new ApiException(
          ErrorCode.VALIDATION_ERROR,
          Map.of("description", "Mô tả cần từ 5 đến 2000 ký tự để phân tích."));
    }
    return cleaned;
  }

  private static String resolveCategoryName(
      List<ServiceCategoryResponse> categories, Long categoryId) {
    if (categoryId == null) {
      return null;
    }
    return categories.stream()
        .filter(cat -> categoryId.equals(cat.id()))
        .map(ServiceCategoryResponse::name)
        .findFirst()
        .orElse(null);
  }

  private static String normalizeKey(String name) {
    return name == null ? "" : name.strip().toLowerCase(Locale.ROOT);
  }

  private void throttle(long userId, Instant now) {
    Instant cutoff = now.minus(WINDOW);
    Deque<Instant> timestamps = recent.computeIfAbsent(userId, ignored -> new ArrayDeque<>());
    synchronized (timestamps) {
      while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
        timestamps.pollFirst();
      }
      if (timestamps.size() >= properties.requestsPerMinute()) {
        throw new ApiException(ErrorCode.GEOCODING_RATE_LIMITED);
      }
      timestamps.addLast(now);
    }
  }
}
