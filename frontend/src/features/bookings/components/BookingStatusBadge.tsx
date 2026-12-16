import {
  AlertTriangle,
  CalendarCheck,
  CheckCircle2,
  ClipboardCheck,
  Hammer,
  MapPinCheck,
  Navigation,
  OctagonX,
  Wallet,
  XCircle,
} from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { BOOKING_STATUS_LABEL } from '@/features/bookings/lib/labels';
import type { BookingStatus } from '@/features/bookings/types';

const VARIANT = {
  CONFIRMED: { variant: 'info', icon: CalendarCheck },
  ON_THE_WAY: { variant: 'info', icon: Navigation },
  ARRIVED: { variant: 'info', icon: MapPinCheck },
  IN_PROGRESS: { variant: 'info', icon: Hammer },
  AWAITING_CONFIRMATION: { variant: 'warning', icon: ClipboardCheck },
  AWAITING_PAYMENT: { variant: 'warning', icon: Wallet },
  COMPLETED: { variant: 'success', icon: CheckCircle2 },
  CANCELLED: { variant: 'muted', icon: XCircle },
  TERMINATED: { variant: 'muted', icon: OctagonX },
  DISPUTED: { variant: 'destructive', icon: AlertTriangle },
} as const;

export function BookingStatusBadge({ status }: { status: BookingStatus }) {
  const { variant, icon: Icon } = VARIANT[status] ?? { variant: 'outline', icon: CalendarCheck };
  return (
    <Badge variant={variant}>
      <Icon aria-hidden="true" />
      {BOOKING_STATUS_LABEL[status] ?? status}
    </Badge>
  );
}
