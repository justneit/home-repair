import { useMutation } from '@tanstack/react-query';
import { Check, Info, ShieldAlert, Sparkles } from 'lucide-react';
import { useContext } from 'react';
import { IconTile } from '@/components/IconTile';
import { Alert } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { aiApi } from '@/features/ai/api/ai-api';
import type { AiUrgency } from '@/features/ai/types';
import { AuthContext } from '@/features/auth/context/auth-context';
import { getApiError } from '@/features/auth/lib/error-messages';
import { formatMoney } from '@/features/quotations/lib/labels';

const URGENCY_META: Record<
  AiUrgency,
  { label: string; variant: 'muted' | 'info' | 'destructive' }
> = {
  LOW: { label: 'Mức độ: Thông thường', variant: 'muted' },
  MEDIUM: { label: 'Mức độ: Cần xử lý sớm', variant: 'info' },
  HIGH: { label: 'Mức độ: Khẩn cấp', variant: 'destructive' },
};

export function AiIssueAssistant({
  description,
  selectedCategoryId,
  onApplyCategory,
}: {
  description: string;
  selectedCategoryId: string;
  onApplyCategory: (categoryId: string) => void;
}) {
  const auth = useContext(AuthContext);
  const analyze = useMutation({
    mutationFn: () =>
      aiApi.analyze({
        description: description.trim(),
        selectedCategoryId: selectedCategoryId ? Number(selectedCategoryId) : null,
      }),
  });

  if (auth?.user?.role !== 'CUSTOMER') {
    return null;
  }

  const trimmed = description.trim();
  const canAnalyze = trimmed.length >= 10 && !analyze.isPending;
  const result = analyze.data;
  const suggestedId =
    result?.suggestedCategoryId !== null && result?.suggestedCategoryId !== undefined
      ? String(result.suggestedCategoryId)
      : null;
  const isApplied = suggestedId !== null && suggestedId === selectedCategoryId;

  const runnerUps =
    result?.alternatives.filter(
      (alt) =>
        alt.categoryId !== null && String(alt.categoryId) !== suggestedId && alt.confidence >= 0.08,
    ) ?? [];

  return (
    <section
      aria-label="Trợ lý AI phân tích sự cố"
      className="grid gap-3.5 rounded-2xl border bg-card p-4 sm:p-5"
    >
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <IconTile icon={Sparkles} className="size-9 shrink-0" />
          <div className="grid gap-0.5">
            <p className="text-sm font-bold">Trợ lý AI phân tích sự cố</p>
            <p className="text-xs text-muted-foreground">
              Nhập mô tả (ít nhất 10 ký tự) để AI tự gợi ý danh mục, độ khẩn cấp và chi phí tham
              khảo.
            </p>
          </div>
        </div>
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={!canAnalyze}
          onClick={() => analyze.mutate()}
        >
          <Sparkles aria-hidden="true" />
          {analyze.isPending ? 'Đang phân tích…' : 'Phân tích bằng AI'}
        </Button>
      </div>

      {analyze.isError && (
        <Alert variant="destructive" role="alert">
          <Info aria-hidden="true" />
          <div>
            {getApiError(analyze.error)?.message ??
              'Chưa thể phân tích mô tả lúc này. Vui lòng thử lại sau.'}
          </div>
        </Alert>
      )}

      {result && !result.available && (
        <Alert variant="info" role="status">
          <Info aria-hidden="true" />
          <div>
            Dịch vụ AI nội bộ hiện chưa bật. Bạn vẫn có thể chọn danh mục và gửi yêu cầu như bình
            thường.
          </div>
        </Alert>
      )}

      {result && result.available && (
        <div className="grid gap-3 border-t pt-3.5 text-sm">
          <div className="flex flex-wrap items-center justify-between gap-2.5">
            <div className="flex flex-wrap items-center gap-2">
              <span className="text-muted-foreground">Gợi ý dịch vụ:</span>
              <span className="font-bold">{result.suggestedCategoryName}</span>
              <Badge variant="highlight">{Math.round(result.confidence * 100)}% phù hợp</Badge>
              {result.urgency && (
                <Badge variant={URGENCY_META[result.urgency].variant}>
                  {URGENCY_META[result.urgency].label}
                </Badge>
              )}
            </div>

            {suggestedId &&
              (isApplied ? (
                <Badge variant="success">
                  <Check aria-hidden="true" /> Đã chọn danh mục này
                </Badge>
              ) : (
                <Button type="button" size="sm" onClick={() => onApplyCategory(suggestedId)}>
                  Áp dụng danh mục
                </Button>
              ))}
          </div>

          {runnerUps.length > 0 && (
            <div className="flex flex-wrap items-center gap-2 text-xs">
              <span className="text-muted-foreground">Gợi ý liên quan:</span>
              {runnerUps.map((alt) => (
                <Button
                  key={alt.categoryName}
                  type="button"
                  variant="secondary"
                  size="sm"
                  className="h-7 px-2.5 text-xs"
                  onClick={() => alt.categoryId !== null && onApplyCategory(String(alt.categoryId))}
                >
                  {alt.categoryName} ({Math.round(alt.confidence * 100)}%)
                </Button>
              ))}
            </div>
          )}

          <div className="rounded-xl border bg-background px-3.5 py-2.5">
            <p className="font-semibold">
              Chi phí tham khảo dự kiến: {formatMoney(result.estimatedPriceMin)} –{' '}
              {formatMoney(result.estimatedPriceMax)}
            </p>
            <p className="mt-0.5 text-xs text-muted-foreground">
              Ước tính từ mô hình AI nội bộ dựa trên mô tả sự cố; chi phí thực tế phụ thuộc khảo sát
              và báo giá của thợ.
            </p>
          </div>

          {result.safetyAdvice && (
            <Alert variant={result.urgency === 'HIGH' ? 'destructive' : 'warning'}>
              <ShieldAlert aria-hidden="true" />
              <div>
                <p className="font-semibold">Lưu ý an toàn tạm thời</p>
                <p>{result.safetyAdvice}</p>
              </div>
            </Alert>
          )}
        </div>
      )}
    </section>
  );
}
