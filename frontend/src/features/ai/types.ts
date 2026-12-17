export type AiUrgency = 'LOW' | 'MEDIUM' | 'HIGH';
export type AiPriceLevel = 'LOW' | 'FAIR' | 'HIGH';

export interface AiAnalyzePayload {
  description: string;
  selectedCategoryId?: number | null;
}

export interface AiCategoryMatch {
  categoryId: number | null;
  categoryName: string;
  confidence: number;
}

export interface AiAnalyzeResponse {
  available: boolean;
  suggestedCategoryId: number | null;
  suggestedCategoryName: string | null;
  confidence: number;
  alternatives: AiCategoryMatch[];
  urgency: AiUrgency | null;
  urgencyConfidence: number;
  safetyAdvice: string | null;
  estimatedPriceMin: number;
  estimatedPriceMax: number;
  modelVersion: string | null;
}

export interface AiEvaluatePricePayload {
  description: string;
  categoryId?: number | null;
  quotedPrice: number;
}

export interface AiEvaluatePriceResponse {
  available: boolean;
  level: AiPriceLevel | null;
  estimatedPriceMin: number;
  estimatedPriceMax: number;
  quotedPrice: number;
  summary: string | null;
}
