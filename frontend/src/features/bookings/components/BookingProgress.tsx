import { Check } from 'lucide-react';
import { BOOKING_STEPS } from '@/features/bookings/lib/labels';
import type { BookingMilestones, BookingStatus } from '@/features/bookings/types';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { cn } from '@/lib/utils';

const MILESTONE: Partial<Record<BookingStatus, keyof BookingMilestones>> = {
  CONFIRMED: 'confirmedAt',
  ON_THE_WAY: 'departedAt',
  ARRIVED: 'arrivedAt',
  IN_PROGRESS: 'startedAt',
  AWAITING_CONFIRMATION: 'completionSubmittedAt',
  AWAITING_PAYMENT: 'customerConfirmedAt',
};

/**
 * The service steps with their timestamps. A closed booking (cancelled, terminated, disputed)
 * shows the steps it reached; the closure itself is explained next to it.
 */
export function BookingProgress({
  status,
  milestones,
}: {
  status: BookingStatus;
  milestones: BookingMilestones;
}) {
  const currentIndex = BOOKING_STEPS.findIndex((step) => step.status === status);
  const reached = (index: number) => {
    const key = MILESTONE[BOOKING_STEPS[index].status];
    return currentIndex >= 0 ? index <= currentIndex : Boolean(key && milestones[key]);
  };

  return (
    <ol aria-label="Tiến độ dịch vụ" className="grid gap-0 sm:grid-cols-6">
      {BOOKING_STEPS.map((step, index) => {
        const done = reached(index);
        const current = index === currentIndex;
        const key = MILESTONE[step.status];
        const at = key ? milestones[key] : null;
        return (
          <li
            key={step.status}
            aria-current={current ? 'step' : undefined}
            className="relative flex gap-3 pb-4 last:pb-0 sm:grid sm:justify-items-center sm:gap-2 sm:pb-0 sm:text-center"
          >
            {index < BOOKING_STEPS.length - 1 && (
              <span
                aria-hidden="true"
                className={cn(
                  'absolute top-8 bottom-0 left-4 w-0.5 -translate-x-1/2 sm:top-4 sm:right-[-50%] sm:bottom-auto sm:left-1/2 sm:h-0.5 sm:w-auto sm:translate-x-0',
                  reached(index + 1) ? 'bg-primary' : 'bg-border',
                )}
              />
            )}
            <span
              className={cn(
                'relative z-10 grid size-8 shrink-0 place-items-center rounded-full border-2 text-xs font-bold',
                current
                  ? 'border-primary bg-highlight text-highlight-foreground'
                  : done
                    ? 'border-primary bg-primary text-primary-foreground'
                    : 'border-border bg-card text-muted-foreground',
              )}
            >
              {done && !current ? <Check className="size-4" aria-hidden="true" /> : index + 1}
            </span>
            <span className="grid content-start gap-0.5 pt-1 sm:pt-0">
              <span className={cn('text-sm', current ? 'font-bold' : 'font-semibold')}>
                {step.label}
                <span className="sr-only">
                  {current ? ' (bước hiện tại)' : done ? ' (đã xong)' : ' (chưa đến)'}
                </span>
              </span>
              {at && done && (
                <span className="text-xs text-muted-foreground">{formatDateTime(at)}</span>
              )}
            </span>
          </li>
        );
      })}
    </ol>
  );
}
