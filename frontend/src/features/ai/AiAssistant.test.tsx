import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { aiApi, classifyPriceAgainstRange } from '@/features/ai/api/ai-api';
import { AiIssueAssistant } from '@/features/ai/components/AiIssueAssistant';
import {
  AiPriceLevelBadge,
  AiQuotationRangeBanner,
} from '@/features/ai/components/AiQuotationReference';
import type { AiAnalyzeResponse } from '@/features/ai/types';
import { AuthContext, type AuthContextValue } from '@/features/auth/context/auth-context';
import { makeUser } from '@/test/test-utils';

function renderWithCustomerAuth(ui: ReactNode) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  });
  const authValue: AuthContextValue = {
    status: 'authenticated',
    user: makeUser('CUSTOMER'),
    login: vi.fn(),
    startSession: vi.fn(),
    endSession: vi.fn(),
    logout: vi.fn(),
  };

  return render(
    <QueryClientProvider client={queryClient}>
      <AuthContext.Provider value={authValue}>{ui}</AuthContext.Provider>
    </QueryClientProvider>,
  );
}

const SAMPLE_ANALYSIS: AiAnalyzeResponse = {
  available: true,
  suggestedCategoryId: 1,
  suggestedCategoryName: 'Điện dân dụng',
  confidence: 0.96,
  alternatives: [
    { categoryId: 1, categoryName: 'Điện dân dụng', confidence: 0.96 },
    { categoryId: 4, categoryName: 'Sửa chữa điện gia dụng', confidence: 0.12 },
  ],
  urgency: 'HIGH',
  urgencyConfidence: 0.94,
  safetyAdvice: 'Ngắt ngay CB khu vực gặp sự cố trước khi thợ đến.',
  estimatedPriceMin: 200_000,
  estimatedPriceMax: 450_000,
  modelVersion: '1.0.0',
};

describe('AI Issue & Quotation Assistant', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('analyzes a repair description, shows safety warning, and applies the suggested category', async () => {
    const analyzeSpy = vi.spyOn(aiApi, 'analyze').mockResolvedValue(SAMPLE_ANALYSIS);
    const onApply = vi.fn();

    renderWithCustomerAuth(
      <AiIssueAssistant
        description="Ổ cắm điện phòng bếp cắm ấm siêu tốc bị đánh tia lửa và nhảy CB"
        selectedCategoryId=""
        onApplyCategory={onApply}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: /Phân tích bằng AI/i }));

    await waitFor(() => expect(analyzeSpy).toHaveBeenCalledTimes(1));
    expect(await screen.findByText('Điện dân dụng')).toBeInTheDocument();
    expect(screen.getByText('96% phù hợp')).toBeInTheDocument();
    expect(screen.getByText(/Mức độ: Khẩn cấp/i)).toBeInTheDocument();
    expect(screen.getByText(/Ngắt ngay CB khu vực gặp sự cố/i)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Áp dụng danh mục' }));
    expect(onApply).toHaveBeenCalledWith('1');
  });

  it('shows a calm notice when the local AI service is offline', async () => {
    vi.spyOn(aiApi, 'analyze').mockResolvedValue({
      ...SAMPLE_ANALYSIS,
      available: false,
      suggestedCategoryId: null,
      suggestedCategoryName: null,
    });

    renderWithCustomerAuth(
      <AiIssueAssistant
        description="Máy lạnh trong phòng ngủ chảy nước xuống sàn gỗ"
        selectedCategoryId="3"
        onApplyCategory={vi.fn()}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: /Phân tích bằng AI/i }));
    expect(await screen.findByText(/Dịch vụ AI nội bộ hiện chưa bật/i)).toBeInTheDocument();
  });

  it('classifies quotation totals against the AI reference range', () => {
    expect(classifyPriceAgainstRange(300_000, 200_000, 450_000)).toBe('FAIR');
    expect(classifyPriceAgainstRange(120_000, 200_000, 450_000)).toBe('LOW');
    expect(classifyPriceAgainstRange(700_000, 200_000, 450_000)).toBe('HIGH');

    render(
      <div>
        <AiQuotationRangeBanner analysis={SAMPLE_ANALYSIS} />
        <AiPriceLevelBadge quotedTotal={300_000} analysis={SAMPLE_ANALYSIS} />
      </div>,
    );
    expect(screen.getByText(/Khoảng giá AI tham khảo/i)).toBeInTheDocument();
    expect(screen.getByText('AI: Trong mức tham khảo')).toBeInTheDocument();
  });
});
