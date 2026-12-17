package com.homerepair.ai;

import com.homerepair.ai.AiDtos.AnalyzeRequest;
import com.homerepair.ai.AiDtos.AnalyzeResponse;
import com.homerepair.ai.AiDtos.EvaluatePriceRequest;
import com.homerepair.ai.AiDtos.EvaluatePriceResponse;
import com.homerepair.ai.AiDtos.StatusResponse;
import com.homerepair.config.OpenApiConfig;
import com.homerepair.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Customer endpoints for local AI repair issue classification and quotation price evaluation. */
@RestController
@RequestMapping("/api/v1/customer/ai")
@SecurityRequirement(name = OpenApiConfig.BEARER_SCHEME)
@Tag(
    name = "Customer: AI assistant",
    description = "Self-trained repair issue diagnosis and price range estimation (CUSTOMER)")
public class CustomerAiController {
  private final AiAssistantService aiService;

  public CustomerAiController(AiAssistantService aiService) {
    this.aiService = aiService;
  }

  @GetMapping("/status")
  @Operation(summary = "Check whether the local AI inference service is available")
  public StatusResponse status() {
    return new StatusResponse(aiService.isAvailable());
  }

  @PostMapping("/analyze")
  @Operation(summary = "Classify repair category, urgency, safety advice, and estimated cost range")
  public AnalyzeResponse analyze(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestBody AnalyzeRequest request) {
    return aiService.analyze(principal.id(), request);
  }

  @PostMapping("/evaluate-price")
  @Operation(summary = "Compare a worker's quoted total against the AI-estimated reference range")
  public EvaluatePriceResponse evaluatePrice(
      @AuthenticationPrincipal AuthenticatedUser principal,
      @Valid @RequestBody EvaluatePriceRequest request) {
    return aiService.evaluatePrice(principal.id(), request);
  }
}
