import { CheckCircle2, Send, ShieldOff, XCircle } from 'lucide-react';
import {
  ACTION_LABEL,
  formatDateTime,
  STATUS_LABEL,
} from '@/features/worker-verification/lib/labels';
import type {
  VerificationAction,
  VerificationEvent,
} from '@/features/worker-verification/types/verification';

const ICON: Record<VerificationAction, typeof Send> = {
  SUBMITTED: Send,
  APPROVED: CheckCircle2,
  REJECTED: XCircle,
  REVOKED: ShieldOff,
};

/** Decision history, newest first. Actors are only present in admin responses. */
export function VerificationHistory({ events }: { events: VerificationEvent[] }) {
  if (events.length === 0) {
    return <p className="text-sm text-muted-foreground">Chưa có lịch sử xác minh.</p>;
  }
  return (
    <ol className="grid gap-4">
      {[...events].reverse().map((event) => {
        const Icon = ICON[event.action];
        return (
          <li key={event.id} className="flex gap-3">
            <span className="grid size-8 shrink-0 place-items-center rounded-full border bg-secondary">
              <Icon className="size-4 text-primary" aria-hidden="true" />
            </span>
            <div className="min-w-0 text-sm">
              <p className="font-medium">
                {ACTION_LABEL[event.action]}
                <span className="font-normal text-muted-foreground">
                  {' '}
                  · {STATUS_LABEL[event.fromStatus]} → {STATUS_LABEL[event.toStatus]}
                </span>
              </p>
              <p className="text-muted-foreground">
                {formatDateTime(event.createdAt)}
                {event.actor && ` · ${event.actor.fullName}`}
              </p>
              {event.reason && <p className="mt-1 break-words">Lý do: {event.reason}</p>}
            </div>
          </li>
        );
      })}
    </ol>
  );
}
