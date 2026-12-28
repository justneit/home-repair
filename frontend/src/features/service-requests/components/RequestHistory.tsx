import {
  AlertTriangle,
  Ban,
  CheckCircle2,
  ClipboardCheck,
  Hammer,
  OctagonX,
  PencilLine,
  RotateCcw,
  Send,
  UserCheck,
  XCircle,
} from 'lucide-react';
import { ACTION_LABEL, formatDateTime } from '@/features/service-requests/lib/labels';
import type { RequestEvent, ServiceRequestAction } from '@/features/service-requests/types';

const ICON: Record<ServiceRequestAction, typeof Send> = {
  CREATED: Send,
  EXPIRED: AlertTriangle,
  UPDATED: PencilLine,
  CANCELLED: Ban,
  WORKER_ASSIGNED: UserCheck,
  SERVICE_STARTED: Hammer,
  WORK_CONFIRMED: ClipboardCheck,
  BOOKING_CANCELLED: XCircle,
  SERVICE_TERMINATED: OctagonX,
  DISPUTE_OPENED: AlertTriangle,
  REOPENED: RotateCcw,
  COMPLETED: CheckCircle2,
};

/** Activity history, newest first. */
export function RequestHistory({ events }: { events: RequestEvent[] }) {
  return (
    <ol className="grid gap-4">
      {[...events].reverse().map((event) => {
        const Icon = ICON[event.action] ?? Send;
        return (
          <li key={event.id} className="flex gap-3">
            <span className="grid size-8 shrink-0 place-items-center rounded-full border bg-secondary">
              <Icon className="size-4 text-primary" aria-hidden="true" />
            </span>
            <div className="min-w-0 text-sm">
              <p className="font-semibold">{ACTION_LABEL[event.action] ?? event.action}</p>
              <p className="text-muted-foreground">{formatDateTime(event.createdAt)}</p>
              {event.note && <p className="mt-1 wrap-anywhere">Lý do: {event.note}</p>}
            </div>
          </li>
        );
      })}
    </ol>
  );
}
