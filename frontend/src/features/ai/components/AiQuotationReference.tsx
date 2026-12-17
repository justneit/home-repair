import { AlertTriangle, CheckCircle2, Info, Sparkles } from 'lucide-react';
import { Alert } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { classifyPriceAgainstRange } from '@/features/ai/api/ai-api';
import type { AiAnalyzeResponse, AiPriceLevel } from '@/features/ai/types';
import { formatMoney } from '@/features/quotations/lib/labels';

const LEVEL_BADGE: Record<
  AiPriceLevel,
  {
    label: string;
    variant: 'info' | 'success' | 'warning';
    Icon: typeof CheckCircle2;
  }
> = {
  FAIR: {
    label: 'AI: Trong mức tham khảo',
    variant: 'success',
    Icon: CheckCircle2,
  },
  LOW: {
    label: 'AI: Thấp hơn mặt bằng',
    variant: 'info',
    Icon: Info,
  },
  HIGH: {
    label: 'AI: Cao hơn mặt bằng',
    variant: 'warning',
    Icon: AlertTriangle,
  },
};

export function AiQuotationRangeBanner({ analysis }: { analysis: AiAnalyzeResponse }) {
  if (!analysis.available) {
    return (
      <Alert variant="info" role="status">
        <Info aria-hidden="true" />
        <div>Dịch vụ AI nội bộ hiện chưa bật nên chưa thể đối chiếu khoảng giá tham khảo.</div>
      </Alert>
    );
  }

  return (
    <Alert variant="info" role="status">
      <Sparkles aria-hidden="true" />
      <div>
        <p className="font-semibold">
          Khoảng giá AI tham khảo: {formatMoney(analysis.estimatedPriceMin)} –{' '}
          {formatMoney(analysis.estimatedPriceMax)}
        </p>
        <p className="text-xs">
          Chỉ số đối chiếu mang tính tham khảo dựa trên mô tả yêu cầu; hãy xem kỹ cách xử lý và vật
          tư đi kèm của từng thợ.
        </p>
      </div>
    </Alert>
  );
}

export function AiPriceLevelBadge({
  quotedTotal,
  analysis,
}: {
  quotedTotal: number;
  analysis?: AiAnalyzeResponse;
}) {
  if (!analysis?.available) {
    return null;
  }
  const level = classifyPriceAgainstRange(
    quotedTotal,
    analysis.estimatedPriceMin,
    analysis.estimatedPriceMax,
  );
  const meta = LEVEL_BADGE[level];
  const Icon = meta.Icon;
  return (
    <Badge variant={meta.variant}>
      <Icon aria-hidden="true" /> {meta.label}
    </Badge>
  );
}
