import type { ReactNode } from 'react';
import { formatMoney, formatRate } from '@/features/quotations/lib/labels';
import type { QuotationCommission, QuotationPrice } from '@/features/quotations/types';
import { cn } from '@/lib/utils';

/**
 * Transparent price lines. `commission` is only passed in worker views; customers see what they
 * would pay.
 */
export function PriceBreakdown({
  price,
  commission,
  className,
}: {
  price: Pick<QuotationPrice, 'laborCost' | 'materialCost' | 'estimatedTotal'> & {
    inspectionFee: number | null;
  };
  commission?: Pick<QuotationCommission, 'commissionAmount' | 'workerProceeds'> & {
    rate: number;
  };
  className?: string;
}) {
  return (
    <dl className={cn('grid gap-2 text-sm', className)}>
      <Line label="Tiền công">{formatMoney(price.laborCost)}</Line>
      <Line label="Vật tư, linh kiện">{formatMoney(price.materialCost)}</Line>
      <div className="flex items-baseline justify-between gap-3 border-t pt-2">
        <dt className="font-semibold">Tổng ước tính</dt>
        <dd className="text-lg font-bold">{formatMoney(price.estimatedTotal)}</dd>
      </div>
      {price.inspectionFee !== null && price.inspectionFee > 0 && (
        <Line label="Phí nếu khách dừng sau kiểm tra">{formatMoney(price.inspectionFee)}</Line>
      )}
      {commission && (
        <div className="mt-1 grid gap-2 rounded-xl border bg-background p-3">
          <Line label={`Phí nền tảng ước tính (${formatRate(commission.rate)} tiền công)`}>
            −{formatMoney(commission.commissionAmount)}
          </Line>
          <div className="flex items-baseline justify-between gap-3">
            <dt className="font-semibold">Bạn nhận ước tính</dt>
            <dd className="font-bold">{formatMoney(commission.workerProceeds)}</dd>
          </div>
          <p className="text-xs text-muted-foreground">
            Chỉ là ước tính, không tính trên vật tư. Tỷ lệ được giữ cố định khi lịch hẹn được xác
            nhận.
          </p>
        </div>
      )}
    </dl>
  );
}

function Line({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex items-baseline justify-between gap-3">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="font-semibold tabular-nums">{children}</dd>
    </div>
  );
}
