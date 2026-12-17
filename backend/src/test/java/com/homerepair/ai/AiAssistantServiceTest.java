package com.homerepair.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.homerepair.ai.AiDtos.AnalyzeRequest;
import com.homerepair.ai.AiDtos.EvaluatePriceRequest;
import com.homerepair.ai.AiServiceClient.EvaluatePayload;
import com.homerepair.ai.AiServiceClient.PredictPayload;
import com.homerepair.ai.AiServiceClient.RawCategorySuggestion;
import com.homerepair.common.exception.ApiException;
import com.homerepair.servicecategory.dto.ServiceCategoryResponse;
import com.homerepair.servicecategory.service.ServiceCategoryService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.ResourceAccessException;

class AiAssistantServiceTest {
  private AiServiceClient client;
  private ServiceCategoryService categoryService;
  private Clock clock;

  @BeforeEach
  void setUp() {
    client = mock(AiServiceClient.class);
    categoryService = mock(ServiceCategoryService.class);
    clock = Clock.fixed(Instant.parse("2026-12-16T10:00:00Z"), ZoneOffset.UTC);

    when(categoryService.listActive())
        .thenReturn(
            List.of(
                new ServiceCategoryResponse(1L, "Điện dân dụng", "Điện", true, 10),
                new ServiceCategoryResponse(2L, "Sửa chữa đường nước", "Nước", true, 20),
                new ServiceCategoryResponse(3L, "Sửa chữa máy lạnh", "Máy lạnh", true, 30)));
  }

  @Test
  void mapsPredictedCategoryToActiveDatabaseId() {
    AiProperties props = new AiProperties(true, "http://127.0.0.1:8000", Duration.ofSeconds(2), 10);
    AiAssistantService service = new AiAssistantService(client, props, categoryService, clock);

    when(client.predict("Ổ cắm điện phòng bếp bị cháy khét và nhảy CB", null))
        .thenReturn(
            new PredictPayload(
                "Điện dân dụng",
                0.96,
                List.of(
                    new RawCategorySuggestion("Điện dân dụng", 0.96),
                    new RawCategorySuggestion("Sửa chữa máy lạnh", 0.03)),
                "HIGH",
                0.94,
                "Ngắt ngay CB khu vực gặp sự cố.",
                200_000L,
                450_000L,
                "1.0.0"));

    var res =
        service.analyze(
            42L, new AnalyzeRequest("Ổ cắm điện phòng bếp bị cháy khét và nhảy CB", null));

    assertThat(res.available()).isTrue();
    assertThat(res.suggestedCategoryId()).isEqualTo(1L);
    assertThat(res.suggestedCategoryName()).isEqualTo("Điện dân dụng");
    assertThat(res.urgency()).isEqualTo("HIGH");
    assertThat(res.safetyAdvice()).contains("Ngắt ngay CB");
    assertThat(res.alternatives()).hasSize(2);
    assertThat(res.alternatives().get(1).categoryId()).isEqualTo(3L);
  }

  @Test
  void degradesGracefullyWhenPythonServiceIsOffline() {
    AiProperties props = new AiProperties(true, "http://127.0.0.1:8000", Duration.ofSeconds(2), 10);
    AiAssistantService service = new AiAssistantService(client, props, categoryService, clock);

    when(client.predict("Máy lạnh không mát và chảy nước ở cục lạnh", "Sửa chữa máy lạnh"))
        .thenThrow(new ResourceAccessException("Connection refused"));

    var res =
        service.analyze(42L, new AnalyzeRequest("Máy lạnh không mát và chảy nước ở cục lạnh", 3L));

    assertThat(res.available()).isFalse();
    assertThat(res.suggestedCategoryId()).isNull();
  }

  @Test
  void evaluatesQuotationPriceAndEnforcesRateLimit() {
    AiProperties props = new AiProperties(true, "http://127.0.0.1:8000", Duration.ofSeconds(2), 1);
    AiAssistantService service = new AiAssistantService(client, props, categoryService, clock);

    when(client.evaluatePrice("Vòi nước bồn rửa chén rò nhỏ giọt", "Sửa chữa đường nước", 250_000L))
        .thenReturn(new EvaluatePayload("FAIR", 150_000L, 380_000L, 250_000L, "Hợp lý"));

    var eval =
        service.evaluatePrice(
            99L, new EvaluatePriceRequest("Vòi nước bồn rửa chén rò nhỏ giọt", 2L, 250_000L));
    assertThat(eval.available()).isTrue();
    assertThat(eval.level()).isEqualTo("FAIR");

    assertThatThrownBy(() ->
            service.evaluatePrice(
                99L, new EvaluatePriceRequest("Vòi nước bồn rửa chén rò nhỏ giọt", 2L, 300_000L)))
        .isInstanceOf(ApiException.class);
  }
}
