import { CheckCircle2, CircleDashed, Clock, ShieldOff, XCircle } from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { STATUS_LABEL } from '@/features/worker-verification/lib/labels';
import type { VerificationStatus } from '@/features/worker-verification/types/verification';

const VARIANT = {
  UNVERIFIED: { variant: 'muted', icon: CircleDashed },
  PENDING: { variant: 'warning', icon: Clock },
  APPROVED: { variant: 'success', icon: CheckCircle2 },
  REJECTED: { variant: 'destructive', icon: XCircle },
  REVOKED: { variant: 'destructive', icon: ShieldOff },
} as const;

export function VerificationStatusBadge({ status }: { status: VerificationStatus }) {
  const { variant, icon: Icon } = VARIANT[status];
  return (
    <Badge variant={variant}>
      <Icon aria-hidden="true" />
      {STATUS_LABEL[status]}
    </Badge>
  );
}
