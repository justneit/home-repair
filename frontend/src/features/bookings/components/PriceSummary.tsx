import type { ReactNode } from 'react';
import { Badge } from '@/components/ui/badge';
import { ADJUSTMENT_STATUS_LABEL, PAYMENT_STATUS_LABEL } from '@/features/bookings/lib/labels';
import type {
  BookingAdjustment,
  BookingEarnings,
  BookingPrice,
  BookingSettlement,
  OriginalQuotation,
} from '@/features/bookings/types';
import { formatRate } from '@/features/quotations/lib/labels';
import { formatDateTime, formatMoney } from '@/features/service-requests/lib/labels';

/**
 * The approved price, the originally accepted quotation, every adjustment and the final amount.
 * `earnings` is only passed in worker views.
 */
export function PriceSummary({
  price,
  quotation,
  adjustments,
  settlement,
  earnings,
}: {
  price: BookingPrice;
  quotation: OriginalQuotation;
  adjustments: BookingAdjustment[];
  settlement: BookingSettlement | null;
  earnings?: BookingEarnings;
}) {
  const changed = price.version > 1;
  return (
    <div className="grid gap-4 text-sm">
      <dl className="grid gap-2">
        <Line label="Tiền công">{formatMoney(price.laborCost)}</Line>
        <Line label="Vật tư, linh kiện">{formatMoney(price.materialCost)}</Line>
        <div className="flex items-baseline justify-between gap-3 border-t pt-2">
          <dt className="font-semibold">
            {changed ? `Giá đã duyệt (lần ${price.version})` : 'Giá đã thống nhất'}
          </dt>
          <dd className="text-lg font-bold tabular-nums">{formatMoney(price.total)}</dd>
        </div>
        {price.inspectionFee !== null && price.inspectionFee > 0 && (
          <Line label="Phí nếu khách dừng sau kiểm tra">{formatMoney(price.inspectionFee)}</Line>
        )}
        {changed && <Line label="Báo giá ban đầu">{formatMoney(quotation.total)}</Line>}
      </dl>
      {earnings && !settlement && (
        <dl className="grid gap-2 rounded-xl border bg-background p-3">
          <Line label={`Phí nền tảng ước tính (${formatRate(earnings.commissionRate)} tiền công)`}>
            −{formatMoney(earnings.commissionAmount)}
          </Line>
          <Line label="Bạn nhận ước tính">{formatMoney(earnings.workerProceeds)}</Line>
          <p className="text-xs text-muted-foreground">
            Chỉ tính trên tiền công đã duyệt, không tính vật tư. Phí được ghi nhận khi khách thanh
            toán.
          </p>
        </dl>
      )}
      {settlement && (
        <dl className="grid gap-2 rounded-xl border bg-background p-3">
          {settlement.inspectionFeeCharged !== null ? (
            <Line label="Phí kiểm tra phải trả">
              {formatMoney(settlement.inspectionFeeCharged)}
            </Line>
          ) : (
            <>
              <Line label="Tiền công cuối cùng">{formatMoney(settlement.laborCost)}</Line>
              <Line label="Vật tư cuối cùng">{formatMoney(settlement.materialCost)}</Line>
            </>
          )}
          <div className="flex items-baseline justify-between gap-3 border-t pt-2">
            <dt className="font-semibold">Số tiền thanh toán</dt>
            <dd className="text-lg font-bold tabular-nums">
              {formatMoney(settlement.payableAmount)}
            </dd>
          </div>
          {settlement.commissionAmount !== null && settlement.commissionRate !== null && (
            <>
              <Line label={`Phí nền tảng (${formatRate(settlement.commissionRate)} tiền công)`}>
                −{formatMoney(settlement.commissionAmount)}
              </Line>
              <Line label="Bạn nhận">{formatMoney(settlement.workerProceeds ?? 0)}</Line>
            </>
          )}
          <div className="flex items-center justify-between gap-3">
            <dt className="text-muted-foreground">Thanh toán</dt>
            <dd>
              <Badge variant={settlement.paymentStatus === 'PENDING' ? 'warning' : 'muted'}>
                {PAYMENT_STATUS_LABEL[settlement.paymentStatus]}
              </Badge>
            </dd>
          </div>
          <p className="text-xs text-muted-foreground">
            Thanh toán qua VNPay hoặc tiền mặt ở mục Thanh toán. Hóa đơn chỉ được ghi nhận khi
            Homivo xác nhận.
          </p>
        </dl>
      )}
      {adjustments.length > 0 && (
        <details className="group rounded-xl border p-3">
          <summary className="cursor-pointer rounded-lg font-semibold outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40">
            Lịch sử điều chỉnh giá ({adjustments.length})
          </summary>
          <ol className="mt-3 grid gap-3">
            {[...adjustments].reverse().map((adjustment) => (
              <li key={adjustment.id} className="grid gap-1 border-l-2 border-border pl-3">
                <span className="flex flex-wrap items-center gap-2">
                  <span className="font-semibold">Đề xuất #{adjustment.proposalNumber}</span>
                  <Badge variant={adjustment.status === 'APPROVED' ? 'success' : 'muted'}>
                    {ADJUSTMENT_STATUS_LABEL[adjustment.status]}
                  </Badge>
                </span>
                <span className="tabular-nums">
                  {formatMoney(adjustment.previousTotal)} → {formatMoney(adjustment.total)}
                </span>
                <span className="wrap-anywhere text-muted-foreground">{adjustment.reason}</span>
                {adjustment.decisionNote && (
                  <span className="wrap-anywhere text-muted-foreground">
                    Phản hồi: {adjustment.decisionNote}
                  </span>
                )}
                <span className="text-xs text-muted-foreground">
                  {formatDateTime(adjustment.proposedAt)}
                </span>
              </li>
            ))}
          </ol>
        </details>
      )}
    </div>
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
