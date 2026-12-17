import { apiClient } from '@/services/api-client';
import type {
  AiAnalyzePayload,
  AiAnalyzeResponse,
  AiEvaluatePricePayload,
  AiEvaluatePriceResponse,
  AiPriceLevel,
} from '@/features/ai/types';

export const aiApi = {
  async status(): Promise<{ available: boolean }> {
    const { data } = await apiClient.get<{ available: boolean }>('/v1/customer/ai/status');
    return data;
  },

  async analyze(payload: AiAnalyzePayload): Promise<AiAnalyzeResponse> {
    const { data } = await apiClient.post<AiAnalyzeResponse>('/v1/customer/ai/analyze', payload);
    return data;
  },

  async evaluatePrice(payload: AiEvaluatePricePayload): Promise<AiEvaluatePriceResponse> {
    const { data } = await apiClient.post<AiEvaluatePriceResponse>(
      '/v1/customer/ai/evaluate-price',
      payload,
    );
    return data;
  },
};

export function classifyPriceAgainstRange(
  quotedPrice: number,
  estimatedMin: number,
  estimatedMax: number,
): AiPriceLevel {
  if (quotedPrice < Math.round(estimatedMin * 0.8)) {
    return 'LOW';
  }
  if (quotedPrice > Math.round(estimatedMax * 1.25)) {
    return 'HIGH';
  }
  return 'FAIR';
}
