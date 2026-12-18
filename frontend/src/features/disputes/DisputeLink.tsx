import { Gavel } from 'lucide-react';
import { Link } from 'react-router';
import { buttonVariants } from '@/components/ui/button';
import type { Side } from '@/features/disputes/api';

/** Entry point to the dispute centre for one booking (open a case or follow an existing one). */
export function DisputeLink({ side, bookingId }: { side: Side; bookingId: number }) {
  return (
    <Link
      to={`/${side}/disputes/new?bookingId=${bookingId}`}
      className={buttonVariants({ variant: 'outline', size: 'sm' })}
    >
      <Gavel aria-hidden="true" />
      Khiếu nại
    </Link>
  );
}
