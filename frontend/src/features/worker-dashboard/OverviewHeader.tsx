import { useQueryClient } from '@tanstack/react-query';
import { ArrowUpRight, Search } from 'lucide-react';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Button, buttonVariants } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { quotationKeys } from '@/features/quotations/api/quotations-api';
import { useProfileMutation } from '@/features/worker-profile/api/use-profile-mutation';
import {
  workerProfileApi,
  availabilityLabel,
  type Availability,
} from '@/features/worker-profile/api/worker-profile-api';
import { cn } from '@/lib/utils';

function AvailabilitySwitch({ status }: { status: Availability }) {
  const client = useQueryClient();
  const update = useProfileMutation(workerProfileApi.updateAvailability);
  const on = status === 'AVAILABLE';
  return (
    <div className="flex flex-col items-start gap-1 sm:items-end">
      <Button
        role="switch"
        aria-label="Nhận việc"
        aria-checked={on}
        disabled={update.isPending}
        variant="ghost"
        className="h-11 border border-primary-foreground/30 text-primary-foreground hover:bg-primary-hover hover:text-primary-foreground focus-visible:ring-highlight/60"
        onClick={() =>
          update.mutate(on ? 'UNAVAILABLE' : 'AVAILABLE', {
            onSuccess: () => client.invalidateQueries({ queryKey: quotationKeys.jobs }),
          })
        }
      >
        {update.isPending ? 'Đang cập nhật…' : availabilityLabel[status]}
        <span
          aria-hidden="true"
          className={cn(
            'flex h-5 w-9 rounded-full p-0.5',
            on ? 'justify-end bg-highlight' : 'bg-primary-foreground/60',
          )}
        >
          <span className="size-4 rounded-full bg-primary" />
        </span>
      </Button>
      {update.isError && (
        <p role="alert" className="text-sm">
          Không thể đổi trạng thái. Vui lòng thử lại.
        </p>
      )}
    </div>
  );
}

export function OverviewHeader({
  today,
  count,
  status,
}: {
  today: string;
  count?: number;
  status?: Availability;
}) {
  const { user } = useAuth();
  const date = new Date(today + 'T00:00:00Z').toLocaleDateString('vi-VN', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
    timeZone: 'Asia/Ho_Chi_Minh',
  });
  return (
    <section className="grid gap-5 rounded-3xl bg-primary p-5 text-primary-foreground sm:p-7">
      <PageHeader
        eyebrow={date}
        title={`Xin chào, ${user?.fullName}!`}
        description={
          count === undefined
            ? undefined
            : count
              ? `Bạn có ${count} lịch hẹn cần thực hiện hôm nay.`
              : 'Hôm nay bạn không còn lịch hẹn cần thực hiện.'
        }
        className="wrap-anywhere sm:items-start [&_p]:text-primary-foreground [&_p:first-child]:text-highlight"
        actions={status ? <AvailabilitySwitch status={status} /> : undefined}
      />
      <div className="flex flex-wrap items-center gap-3">
        <Link
          to="/worker/jobs"
          className={buttonVariants({
            variant: 'highlight',
            className: 'h-11 focus-visible:ring-highlight/60',
          })}
        >
          <Search aria-hidden="true" />
          Tìm việc ngay
        </Link>
        <Link
          to="/worker/bookings?view=calendar"
          className="inline-flex min-h-10 items-center gap-1 rounded-full px-2 text-sm font-semibold hover:underline focus-visible:ring-highlight/60"
        >
          Xem lịch <ArrowUpRight aria-hidden="true" className="size-4" />
        </Link>
      </div>
    </section>
  );
}
