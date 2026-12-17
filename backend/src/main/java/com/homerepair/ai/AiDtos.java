package com.homerepair.ai;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Request and response payloads for the customer AI issue & price assistant. */
public final class AiDtos {
  private AiDtos() {}

  public record StatusResponse(boolean available) {}

  public record AnalyzeRequest(
      @NotBlank @Size(min = 5, max = 2000) String description, Long selectedCategoryId) {}

  public record CategoryMatch(Long categoryId, String categoryName, double confidence) {}

  public record AnalyzeResponse(
      boolean available,
      Long suggestedCategoryId,
      String suggestedCategoryName,
      double confidence,
      List<CategoryMatch> alternatives,
      String urgency,
      double urgencyConfidence,
      String safetyAdvice,
      long estimatedPriceMin,
      long estimatedPriceMax,
      String modelVersion) {

    public static AnalyzeResponse unavailable() {
      return new AnalyzeResponse(false, null, null, 0.0, List.of(), null, 0.0, null, 0L, 0L, null);
    }
  }

  public record EvaluatePriceRequest(
      @NotBlank @Size(min = 5, max = 2000) String description,
      Long categoryId,
      @Min(1) long quotedPrice) {}

  public record EvaluatePriceResponse(
      boolean available,
      String level,
      long estimatedPriceMin,
      long estimatedPriceMax,
      long quotedPrice,
      String summary) {

    public static EvaluatePriceResponse unavailable(long quotedPrice) {
      return new EvaluatePriceResponse(false, null, 0L, 0L, quotedPrice, null);
    }
  }
}
