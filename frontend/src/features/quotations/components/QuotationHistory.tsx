import { CheckCircle2, PencilLine, Send, Undo2, XCircle } from 'lucide-react';
import {
  CLOSED_REASON_LABEL,
  QUOTATION_ACTION_LABEL,
  formatMoney,
} from '@/features/quotations/lib/labels';
import type {
  QuotationAction,
  QuotationClosedReason,
  QuotationEvent,
} from '@/features/quotations/types';
import { formatDateTime } from '@/features/service-requests/lib/labels';

const ICON: Record<QuotationAction, typeof Send> = {
  SUBMITTED: Send,
  UPDATED: PencilLine,
  WITHDRAWN: Undo2,
  ACCEPTED: CheckCircle2,
  CLOSED: XCircle,
};

/** Quotation history, newest first, with the total of each revision. */
export function QuotationHistory({ events }: { events: QuotationEvent[] }) {
  return (
    <ol className="grid gap-4">
      {[...events].reverse().map((event) => {
        const Icon = ICON[event.action] ?? Send;
        const note =
          event.action === 'CLOSED'
            ? CLOSED_REASON_LABEL[event.note as QuotationClosedReason]
            : event.note && `Lý do: ${event.note}`;
        return (
          <li key={event.id} className="flex gap-3">
            <span className="grid size-8 shrink-0 place-items-center rounded-full border bg-secondary">
              <Icon className="size-4 text-primary" aria-hidden="true" />
            </span>
            <div className="min-w-0 text-sm">
              <p className="font-semibold">
                {QUOTATION_ACTION_LABEL[event.action] ?? event.action}
                {(event.action === 'SUBMITTED' || event.action === 'UPDATED') &&
                  ` · ${formatMoney(event.price.estimatedTotal)}`}
              </p>
              <p className="text-muted-foreground">
                {formatDateTime(event.createdAt)} · Phiên bản {event.revision}
              </p>
              {note && <p className="mt-1 wrap-anywhere">{note}</p>}
            </div>
          </li>
        );
      })}
    </ol>
  );
}
