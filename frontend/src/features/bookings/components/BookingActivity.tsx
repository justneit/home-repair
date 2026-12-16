import { ACTOR_LABEL, BOOKING_ACTION_LABEL } from '@/features/bookings/lib/labels';
import type { BookingEvent } from '@/features/bookings/types';
import { formatDateTime } from '@/features/service-requests/lib/labels';

/** Who did what and when, newest first. */
export function BookingActivity({ events }: { events: BookingEvent[] }) {
  if (events.length === 0) {
    return <p className="text-sm text-muted-foreground">Chưa có hoạt động.</p>;
  }
  return (
    <ol className="grid gap-3">
      {[...events].reverse().map((event) => (
        <li key={event.id} className="grid gap-0.5 border-l-2 border-border pl-3 text-sm">
          <span className="font-semibold">
            {BOOKING_ACTION_LABEL[event.action] ?? event.action}
          </span>
          <span className="text-xs text-muted-foreground">
            {ACTOR_LABEL[event.actorRole]} · {formatDateTime(event.createdAt)}
          </span>
          {event.note && (
            <span className="wrap-anywhere whitespace-pre-line text-muted-foreground">
              {event.note}
            </span>
          )}
        </li>
      ))}
    </ol>
  );
}
