import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { CalendarClock, ChevronRight, FileText, MapPin, Search } from 'lucide-react';
import { Link, useSearchParams } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { PageHeader } from '@/components/PageHeader';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { quotationKeys, workerQuotationsApi } from '@/features/quotations/api/quotations-api';
import { QuotationStatusBadge } from '@/features/quotations/components/QuotationStatusBadge';
import {
  CLOSED_REASON_LABEL,
  appointmentLabel,
  formatMoney,
} from '@/features/quotations/lib/labels';
import { WORKER_ROUTES } from '@/features/quotations/worker-routes';
import type { QuotationStatus } from '@/features/quotations/types';
import { formatShortDate } from '@/features/service-requests/lib/labels';
import { cn } from '@/lib/utils';

const PAGE_SIZE = 10;
const FILTERS: { value: QuotationStatus | ''; label: string }[] = [
  { value: '', label: 'Tất cả' },
  { value: 'SUBMITTED', label: 'Chờ phản hồi' },
  { value: 'ACCEPTED', label: 'Được chọn' },
  { value: 'WITHDRAWN', label: 'Đã rút' },
  { value: 'CLOSED', label: 'Đã đóng' },
];

export function WorkerQuotationsPage() {
  const [params, setParams] = useSearchParams();
  const status = FILTERS.find(({ value }) => value && value === params.get('status'))?.value || '';
  const page = Math.max(Number.parseInt(params.get('page') ?? '1', 10) || 1, 1);
  const quotations = useQuery({
    queryKey: quotationKeys.mineList(status || undefined, page - 1),
    queryFn: () => workerQuotationsApi.list(status || undefined, page - 1, PAGE_SIZE),
    placeholderData: keepPreviousData,
  });

  function update(next: { status?: string; page?: number }) {
    const merged = { status, page, ...next };
    const query = new URLSearchParams();
    if (merged.status) query.set('status', merged.status);
    if (merged.page > 1) query.set('page', String(merged.page));
    setParams(query);
  }

  const data = quotations.data;

  return (
    <section className="mx-auto grid w-full max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <PageHeader
        eyebrow="Khu vực thợ"
        title="Báo giá của tôi"
        description="Theo dõi, chỉnh sửa hoặc rút các báo giá bạn đã gửi."
        actions={
          <Link to={WORKER_ROUTES.jobs} className={buttonVariants({ variant: 'outline' })}>
            <Search aria-hidden="true" /> Tìm việc
          </Link>
        }
      />
      <ul aria-label="Lọc theo trạng thái" className="flex flex-wrap gap-2">
        {FILTERS.map(({ value, label }) => (
          <li key={label}>
            <Button
              variant="outline"
              aria-pressed={status === value}
              className="aria-pressed:border-primary aria-pressed:bg-highlight aria-pressed:text-highlight-foreground"
              onClick={() => update({ status: value, page: 1 })}
            >
              {label}
            </Button>
          </li>
        ))}
      </ul>

      {quotations.isPending && <AccountLoading>Đang tải báo giá…</AccountLoading>}
      {quotations.isError && (
        <AccountFeedback error={quotations.error} retry={() => void quotations.refetch()} />
      )}

      {data && data.totalElements === 0 && (
        <Card>
          <CardContent className="grid justify-items-center gap-3 py-6 text-center">
            <IconTile icon={FileText} />
            <h2 className="text-xl font-bold">
              {status ? 'Không có báo giá ở trạng thái này' : 'Bạn chưa gửi báo giá nào'}
            </h2>
            <p className="max-w-md text-sm text-muted-foreground">
              Tìm yêu cầu phù hợp với dịch vụ và khu vực của bạn để gửi báo giá đầu tiên.
            </p>
            <Link to={WORKER_ROUTES.jobs} className={buttonVariants({ variant: 'default' })}>
              Tìm việc
            </Link>
          </CardContent>
        </Card>
      )}

      {data && data.items.length > 0 && (
        <>
          <p className="text-sm text-muted-foreground" role="status">
            {data.totalElements} báo giá
          </p>
          <ul className={cn('grid gap-3', quotations.isPlaceholderData && 'opacity-60')}>
            {data.items.map((quotation) => (
              <li key={quotation.id}>
                <Link
                  to={WORKER_ROUTES.quotation(quotation.id)}
                  className="group grid gap-3 rounded-2xl border bg-card p-4 transition-colors outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-center sm:p-5"
                >
                  <div className="grid min-w-0 gap-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <QuotationStatusBadge status={quotation.status} />
                      <span className="text-xs font-semibold text-muted-foreground">
                        {quotation.request.category.name}
                      </span>
                    </div>
                    <h2 className="text-lg font-bold wrap-anywhere">{quotation.request.title}</h2>
                    <ul className="flex flex-wrap gap-x-4 gap-y-1 text-sm text-muted-foreground">
                      <li className="flex items-center gap-1.5">
                        <MapPin className="size-4 shrink-0" aria-hidden="true" />
                        {quotation.request.wardName}, {quotation.request.provinceName}
                      </li>
                      <li className="flex items-center gap-1.5">
                        <CalendarClock className="size-4 shrink-0" aria-hidden="true" />
                        Hẹn {appointmentLabel(quotation.appointment)}
                      </li>
                    </ul>
                    {quotation.closedReason && (
                      <p className="text-sm">{CLOSED_REASON_LABEL[quotation.closedReason]}</p>
                    )}
                  </div>
                  <div className="flex items-center justify-between gap-3 sm:justify-end">
                    <div className="grid text-sm sm:text-right">
                      <span className="font-bold">
                        {formatMoney(quotation.price.estimatedTotal)}
                      </span>
                      <span className="text-muted-foreground">
                        Cập nhật {formatShortDate(quotation.updatedAt)}
                      </span>
                    </div>
                    <ChevronRight
                      className="size-5 text-muted-foreground transition-transform group-hover:translate-x-0.5 motion-reduce:transition-none motion-reduce:group-hover:translate-x-0"
                      aria-hidden="true"
                    />
                  </div>
                </Link>
              </li>
            ))}
          </ul>
          {data.totalPages > 1 && (
            <nav aria-label="Phân trang" className="flex items-center justify-between gap-3">
              <Button
                variant="outline"
                disabled={page <= 1 || quotations.isFetching}
                onClick={() => update({ page: page - 1 })}
              >
                Trang trước
              </Button>
              <span className="text-sm text-muted-foreground">
                Trang {page}/{data.totalPages}
              </span>
              <Button
                variant="outline"
                disabled={page >= data.totalPages || quotations.isFetching}
                onClick={() => update({ page: page + 1 })}
              >
                Trang sau
              </Button>
            </nav>
          )}
        </>
      )}
    </section>
  );
}
