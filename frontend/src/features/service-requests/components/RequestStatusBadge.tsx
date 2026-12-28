import {
  AlertTriangle,
  CalendarCheck,
  CheckCircle2,
  CircleDot,
  Hammer,
  OctagonX,
  RotateCcw,
  Wallet,
  XCircle,
} from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { STATUS_LABEL } from '@/features/service-requests/lib/labels';
import type { ServiceRequestStatus } from '@/features/service-requests/types';

const VARIANT = {
  EXPIRED: { variant: 'muted', icon: AlertTriangle },
  OPEN: { variant: 'success', icon: CircleDot },
  ASSIGNED: { variant: 'info', icon: CalendarCheck },
  IN_PROGRESS: { variant: 'info', icon: Hammer },
  AWAITING_PAYMENT: { variant: 'warning', icon: Wallet },
  COMPLETED: { variant: 'success', icon: CheckCircle2 },
  WORKER_CANCELLED: { variant: 'warning', icon: RotateCcw },
  CANCELLED: { variant: 'muted', icon: XCircle },
  TERMINATED: { variant: 'muted', icon: OctagonX },
  DISPUTED: { variant: 'destructive', icon: AlertTriangle },
} as const;

export function RequestStatusBadge({ status }: { status: ServiceRequestStatus }) {
  const { variant, icon: Icon } = VARIANT[status] ?? { variant: 'outline', icon: CircleDot };
  return (
    <Badge variant={variant}>
      <Icon aria-hidden="true" />
      {STATUS_LABEL[status] ?? status}
    </Badge>
  );
}
