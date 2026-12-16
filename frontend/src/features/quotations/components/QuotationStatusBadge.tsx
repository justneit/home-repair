import { CheckCircle2, Clock, Undo2, XCircle } from 'lucide-react';
import { Badge } from '@/components/ui/badge';
import { QUOTATION_STATUS_LABEL } from '@/features/quotations/lib/labels';
import type { QuotationStatus } from '@/features/quotations/types';

const VARIANT = {
  SUBMITTED: { variant: 'warning', icon: Clock },
  ACCEPTED: { variant: 'success', icon: CheckCircle2 },
  WITHDRAWN: { variant: 'muted', icon: Undo2 },
  CLOSED: { variant: 'muted', icon: XCircle },
} as const;

export function QuotationStatusBadge({ status }: { status: QuotationStatus }) {
  const { variant, icon: Icon } = VARIANT[status] ?? { variant: 'outline', icon: Clock };
  return (
    <Badge variant={variant}>
      <Icon aria-hidden="true" />
      {QUOTATION_STATUS_LABEL[status] ?? status}
    </Badge>
  );
}
