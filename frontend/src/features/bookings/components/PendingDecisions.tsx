import { CalendarClock, ReceiptText } from 'lucide-react';
import type { ReactNode } from 'react';
import { IconTile } from '@/components/IconTile';
import { timeRange } from '@/features/bookings/lib/labels';
import type { BookingAdjustment, BookingReschedule } from '@/features/bookings/types';
import { formatCalendarDate, formatMoney } from '@/features/service-requests/lib/labels';

/** A pending price adjustment, old and new amounts side by side. */
export function PendingAdjustment({
  adjustment,
  title,
  children,
}: {
  adjustment: BookingAdjustment;
  title: string;
  children?: ReactNode;
}) {
  const diff = adjustment.total - adjustment.previousTotal;
  return (
    <section className="grid gap-3 rounded-2xl border border-warning/25 bg-warning/6 p-4 sm:p-5">
      <div className="flex items-start gap-3">
        <IconTile icon={ReceiptText} />
        <div className="grid gap-1">
          <h3 className="font-bold">{title}</h3>
          <p className="text-sm wrap-anywhere">{adjustment.reason}</p>
        </div>
      </div>
      <table className="w-full text-sm">
        <caption className="sr-only">So sánh giá hiện tại và giá đề xuất</caption>
        <thead>
          <tr className="text-xs text-muted-foreground">
            <th scope="col" className="text-left font-semibold">
              Khoản
            </th>
            <th scope="col" className="text-right font-semibold">
              Hiện tại
            </th>
            <th scope="col" className="text-right font-semibold">
              Đề xuất
            </th>
          </tr>
        </thead>
        <tbody className="tabular-nums">
          <tr>
            <th scope="row" className="py-1 text-left font-normal">
              Tiền công
            </th>
            <td className="text-right">{formatMoney(adjustment.previousLaborCost)}</td>
            <td className="text-right font-semibold">{formatMoney(adjustment.laborCost)}</td>
          </tr>
          <tr>
            <th scope="row" className="py-1 text-left font-normal">
              Vật tư
            </th>
            <td className="text-right">{formatMoney(adjustment.previousMaterialCost)}</td>
            <td className="text-right font-semibold">{formatMoney(adjustment.materialCost)}</td>
          </tr>
          <tr className="border-t">
            <th scope="row" className="py-1 text-left font-semibold">
              Tổng
            </th>
            <td className="text-right">{formatMoney(adjustment.previousTotal)}</td>
            <td className="text-right font-bold">
              {formatMoney(adjustment.total)}
              <span className="block text-xs font-semibold">
                {diff >= 0 ? '+' : '−'}
                {formatMoney(Math.abs(diff))}
              </span>
            </td>
          </tr>
        </tbody>
      </table>
      {children && <div className="flex flex-wrap gap-2">{children}</div>}
    </section>
  );
}

/** A pending appointment change. */
export function PendingReschedule({
  reschedule,
  title,
  children,
}: {
  reschedule: BookingReschedule;
  title: string;
  children?: ReactNode;
}) {
  return (
    <section className="grid gap-3 rounded-2xl border border-info/25 bg-info/6 p-4 sm:p-5">
      <div className="flex items-start gap-3">
        <IconTile icon={CalendarClock} />
        <div className="grid gap-1 text-sm">
          <h3 className="text-base font-bold">{title}</h3>
          <p>
            <span className="text-muted-foreground line-through">
              {timeRange({
                time: reschedule.previousTime,
                durationMinutes: reschedule.durationMinutes,
              })}
              , {formatCalendarDate(reschedule.previousDate)}
            </span>
            <span className="sr-only"> đổi thành </span>
            <span className="block font-semibold">
              {timeRange({
                time: reschedule.proposedTime,
                durationMinutes: reschedule.durationMinutes,
              })}
              , {formatCalendarDate(reschedule.proposedDate)}
            </span>
          </p>
          <p className="wrap-anywhere">Lý do: {reschedule.reason}</p>
        </div>
      </div>
      {children && <div className="flex flex-wrap gap-2">{children}</div>}
    </section>
  );
}
