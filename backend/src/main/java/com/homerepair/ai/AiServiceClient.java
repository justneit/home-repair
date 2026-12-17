package com.homerepair.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.net.http.HttpClient;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** HTTP client talking to the local self-trained FastAPI inference server. */
@Component
class AiServiceClient {
  private final RestClient http;

  @Autowired
  AiServiceClient(AiProperties properties) {
    this(properties, RestClient.builder().requestFactory(requestFactory(properties)));
  }

  AiServiceClient(AiProperties properties, RestClient.Builder builder) {
    this.http = builder.baseUrl(properties.baseUrl()).build();
  }

  private static JdkClientHttpRequestFactory requestFactory(AiProperties properties) {
    var jdk = HttpClient.newBuilder().connectTimeout(properties.timeout()).build();
    var factory = new JdkClientHttpRequestFactory(jdk);
    factory.setReadTimeout(properties.timeout());
    return factory;
  }

  HealthPayload health() {
    return http.get().uri("/health").retrieve().body(HealthPayload.class);
  }

  PredictPayload predict(String description, String selectedCategoryName) {
    return http.post()
        .uri("/predict")
        .contentType(MediaType.APPLICATION_JSON)
        .body(new PredictBody(description, selectedCategoryName))
        .retrieve()
        .body(PredictPayload.class);
  }

  EvaluatePayload evaluatePrice(String description, String categoryName, long quotedPrice) {
    return http.post()
        .uri("/evaluate-price")
        .contentType(MediaType.APPLICATION_JSON)
        .body(new EvaluateBody(description, categoryName, quotedPrice))
        .retrieve()
        .body(EvaluatePayload.class);
  }

  record PredictBody(String description, String selectedCategoryName) {}

  record EvaluateBody(String description, String categoryName, long quotedPrice) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record HealthPayload(String status, String modelVersion) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record RawCategorySuggestion(String categoryName, double confidence) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record PredictPayload(
      String suggestedCategoryName,
      double confidence,
      List<RawCategorySuggestion> alternatives,
      String urgency,
      double urgencyConfidence,
      String safetyAdvice,
      long estimatedPriceMin,
      long estimatedPriceMax,
      String modelVersion) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record EvaluatePayload(
      String level,
      long estimatedPriceMin,
      long estimatedPriceMax,
      long quotedPrice,
      String summary) {}
}
