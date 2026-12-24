import {
  ArrowUpRight,
  CalendarDays,
  ChevronRight,
  FileText,
  Star,
  Wallet,
  type LucideIcon,
} from 'lucide-react';
import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { Card, CardTitle } from '@/components/ui/card';
import { Badge } from '@/components/ui/badge';
import { buttonVariants } from '@/components/ui/button';
import { BOOKING_STATUS_LABEL } from '@/features/bookings/lib/labels';
import { money } from '@/features/finance/labels';
import { RecentNotifications } from '@/features/notifications/Notifications';
import { EligibilityNotice } from '@/features/quotations/components/EligibilityNotice';
import { WORKER_ROUTES } from '@/features/quotations/worker-routes';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { WorkerProfileCard } from '@/features/worker-verification/components/WorkerProfileCard';
import { OverviewHeader } from './OverviewHeader';
import { useDashboard } from './use-dashboard';

function Metric({
  icon,
  label,
  to,
  value,
  hint,
  error,
}: {
  icon: LucideIcon;
  label: string;
  to: string;
  value?: string | number;
  hint?: string;
  error: boolean;
}) {
  return (
    <Link
      to={to}
      className="group flex min-w-0 flex-col gap-2 rounded-2xl border bg-card p-4 hover:border-primary/40 sm:p-5"
    >
      <div className="flex items-center justify-between">
        <IconTile icon={icon} />
        <ArrowUpRight
          className="size-4 text-muted-foreground group-hover:text-primary"
          aria-hidden="true"
        />
      </div>
      <span className="text-sm font-medium">{label}</span>
      {value !== undefined ? (
        <strong className="font-heading text-xl tracking-tight wrap-anywhere tabular-nums sm:text-2xl">
          {value}
        </strong>
      ) : (
        <span className="text-sm text-muted-foreground">
          {error ? 'Chưa tải được' : 'Đang tải…'}
        </span>
      )}
      {hint && <span className="text-xs text-muted-foreground">{hint}</span>}
    </Link>
  );
}

function Panel({ title, to, children }: { title: string; to: string; children: ReactNode }) {
  return (
    <Card className="min-w-0 gap-3 p-4 sm:p-6">
      <div className="flex flex-wrap items-center justify-between gap-x-2">
        <CardTitle as="h2" className="text-lg">
          {title}
        </CardTitle>
        <Link
          aria-label={`Xem tất cả: ${title}`}
          to={to}
          className="inline-flex min-h-10 items-center gap-1 rounded-lg text-sm font-semibold text-primary hover:underline"
        >
          Xem tất cả <ArrowUpRight className="size-4" aria-hidden="true" />
        </Link>
      </div>
      {children}
    </Card>
  );
}

function ListMessage({
  pending,
  error,
  empty,
}: {
  pending: boolean;
  error: boolean;
  empty: string;
}) {
  return (
    <p
      role="status"
      className="my-auto rounded-xl border border-dashed px-4 py-8 text-center text-sm text-muted-foreground"
    >
      {error ? 'Không tải được dữ liệu. Vui lòng thử lại.' : pending ? 'Đang tải…' : empty}
    </p>
  );
}

const calendar = '/worker/bookings?view=calendar';
const opportunities = '/worker/jobs?quoted=NOT_QUOTED';

export function Dashboard() {
  const { today, income, bookings, quotes, reviews, eligibility, jobs } = useDashboard();
  const score = reviews.data?.summary?.score;
  const count = bookings.data?.totalElements;
  const earnings = income.data;
  const change =
    earnings && earnings.last > 0 ? Math.round((earnings.net / earnings.last - 1) * 100) : null;
  return (
    <div className="grid min-w-0 gap-5">
      <OverviewHeader today={today} count={count} status={eligibility.data?.availability} />
      <section
        aria-label="Thống kê công việc"
        className="grid grid-cols-2 gap-3 min-[1180px]:grid-cols-4 sm:gap-4"
      >
        <Metric
          icon={Wallet}
          label="Thu nhập tháng này"
          to="/worker/earnings"
          value={earnings && money(earnings.net)}
          hint={
            change === null
              ? 'Thực nhận trong tháng'
              : `${change > 0 ? '+' : ''}${change}% so với cả tháng trước`
          }
          error={income.isError}
        />
        <Metric
          icon={CalendarDays}
          label="Lịch hẹn hôm nay"
          to={calendar}
          value={count}
          hint="Đang làm và sắp tới"
          error={bookings.isError}
        />
        <Metric
          icon={FileText}
          label="Báo giá đang chờ"
          to="/worker/quotations?status=SUBMITTED"
          value={quotes.data?.totalElements}
          hint="Chờ khách phản hồi"
          error={quotes.isError}
        />
        <Metric
          icon={Star}
          label="Đánh giá trung bình"
          to="/worker/reviews"
          value={
            reviews.data
              ? score?.average != null
                ? `${score.average.toLocaleString('vi-VN', { maximumFractionDigits: 2 })} / 5`
                : '—'
              : undefined
          }
          hint={reviews.data ? `${score?.count ?? 0} lượt đánh giá` : undefined}
          error={reviews.isError}
        />
      </section>
      <div className="grid gap-5 min-[1180px]:grid-cols-[minmax(0,1.65fr)_minmax(0,1fr)]">
        <Panel title="Lịch hẹn hôm nay" to={calendar}>
          {bookings.data?.items.length ? (
            <ol>
              {bookings.data.items.map((item) => (
                <li key={item.id} className="group">
                  <Link
                    to={WORKER_ROUTES.booking(item.id)}
                    className="flex items-start gap-3 rounded-xl py-3 hover:bg-accent sm:px-2"
                  >
                    <time
                      dateTime={item.appointment.startsAt}
                      className="w-12 shrink-0 font-semibold tabular-nums"
                    >
                      {item.appointment.time.slice(0, 5)}
                    </time>
                    <span
                      aria-hidden="true"
                      className="relative w-3 shrink-0 self-stretch before:absolute before:top-1.5 before:size-3 before:rounded-full before:border-2 before:border-primary before:bg-secondary after:absolute after:top-5 after:-bottom-7 after:left-1/2 after:border-l group-last:after:hidden"
                    />
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center justify-between gap-1">
                        <span className="font-semibold wrap-anywhere">{item.title}</span>
                        <Badge variant={item.status === 'CONFIRMED' ? 'outline' : 'info'}>
                          {BOOKING_STATUS_LABEL[item.status]}
                        </Badge>
                      </div>
                      <p className="mt-1 text-sm text-muted-foreground">
                        {item.wardName}, {item.provinceName}
                      </p>
                    </div>
                    <ChevronRight className="mt-1 size-4 shrink-0" aria-hidden="true" />
                  </Link>
                </li>
              ))}
            </ol>
          ) : (
            <ListMessage
              pending={bookings.isPending}
              error={bookings.isError}
              empty="Bạn không còn lịch hẹn nào trong hôm nay."
            />
          )}
        </Panel>
        <WorkerProfileCard />
        <Panel title="Công việc phù hợp" to={opportunities}>
          {eligibility.data && !eligibility.data.eligible ? (
            <EligibilityNotice eligibility={eligibility.data} />
          ) : jobs.data?.items.length ? (
            <ul className="divide-y">
              {jobs.data.items.map((job) => (
                <li key={job.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
                  <div className="min-w-0 flex-1 basis-40">
                    <p className="font-semibold wrap-anywhere">{job.title}</p>
                    <p className="mt-1 text-sm text-muted-foreground">
                      {job.wardName}, {job.provinceName}
                    </p>
                    <time dateTime={job.createdAt} className="text-xs text-muted-foreground">
                      {formatDateTime(job.createdAt)}
                    </time>
                  </div>
                  <Link
                    to={WORKER_ROUTES.job(job.id)}
                    aria-label={`Báo giá cho ${job.title}`}
                    className={buttonVariants({ variant: 'outline' })}
                  >
                    Báo giá
                    <ArrowUpRight aria-hidden="true" />
                  </Link>
                </li>
              ))}
            </ul>
          ) : (
            <ListMessage
              pending={jobs.isPending}
              error={eligibility.isError || jobs.isError}
              empty="Chưa có yêu cầu mới phù hợp với chuyên môn và khu vực của bạn."
            />
          )}
        </Panel>
        <Panel title="Hoạt động gần đây" to="/worker/notifications">
          <RecentNotifications />
        </Panel>
      </div>
    </div>
  );
}
