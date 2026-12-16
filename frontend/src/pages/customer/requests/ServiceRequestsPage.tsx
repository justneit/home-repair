import { keepPreviousData, useQuery } from '@tanstack/react-query';
import {
  CalendarClock,
  FileText,
  ChevronRight,
  ClipboardList,
  MapPin,
  Paperclip,
  Plus,
  Search,
  BellRing,
  Wrench,
} from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { PageHeader } from '@/components/PageHeader';
import { Button, buttonVariants } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { Card, CardContent } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import {
  serviceRequestKeys,
  serviceRequestsApi,
} from '@/features/service-requests/api/service-requests-api';
import { RequestStatusBadge } from '@/features/service-requests/components/RequestStatusBadge';
import { BOOKING_STATUS_LABEL } from '@/features/bookings/lib/labels';
import { appointmentLabel } from '@/features/quotations/lib/labels';
import {
  formatShortDate,
  scheduleLabel,
  STATUS_FILTERS,
} from '@/features/service-requests/lib/labels';
import { REQUEST_ROUTES } from '@/features/service-requests/request-routes';
import { cn } from '@/lib/utils';

const PAGE_SIZE = 10;

export function ServiceRequestsPage() {
  const [params, setParams] = useSearchParams();
  const filter = STATUS_FILTERS.find(({ key }) => key && key === params.get('status'));
  const status = filter?.key ?? '';
  const q = params.get('q')?.trim() ?? '';
  const page = Math.max(Number.parseInt(params.get('page') ?? '1', 10) || 1, 1);
  const [search, setSearch] = useState(q);
  const listParams = { status: filter?.statuses, q, page: page - 1, size: PAGE_SIZE };
  const requests = useQuery({
    queryKey: serviceRequestKeys.list(listParams),
    queryFn: () => serviceRequestsApi.list(listParams),
    placeholderData: keepPreviousData,
  });
  const filtered = Boolean(status || q);

  function update(next: { status?: string; q?: string; page?: number }) {
    const merged = { status, q, page, ...next };
    const query = new URLSearchParams();
    if (merged.status) query.set('status', merged.status);
    if (merged.q) query.set('q', merged.q);
    if (merged.page > 1) query.set('page', String(merged.page));
    setParams(query);
  }

  function handleSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    update({ q: search.trim(), page: 1 });
  }

  const data = requests.data;

  return (
    <section className="mx-auto grid max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <PageHeader
        title="Yêu cầu sửa chữa"
        description="Theo dõi báo giá, lịch hẹn và tiến độ sửa chữa của bạn."
        actions={
          <Link to={REQUEST_ROUTES.create} className={buttonVariants({ variant: 'highlight' })}>
            <Plus aria-hidden="true" /> Đăng yêu cầu mới
          </Link>
        }
      />

      <div className="grid gap-3 md:grid-cols-[minmax(0,1fr)_auto] md:items-center">
        <form role="search" onSubmit={handleSearch} className="flex gap-2">
          <label htmlFor="request-search" className="sr-only">
            Tìm theo tiêu đề hoặc mô tả
          </label>
          <Input
            id="request-search"
            type="search"
            value={search}
            maxLength={100}
            placeholder="Tìm theo tiêu đề hoặc mô tả"
            onChange={(event) => setSearch(event.target.value)}
          />
          <Button
            type="submit"
            variant="outline"
            size="icon"
            aria-label="Tìm kiếm"
            className="size-11 shrink-0"
          >
            <Search aria-hidden="true" />
          </Button>
        </form>
        <ul aria-label="Lọc theo trạng thái" className="flex flex-wrap gap-2">
          {STATUS_FILTERS.map(({ key, label }) => (
            <li key={label}>
              <Button
                variant="outline"
                aria-pressed={status === key}
                className="aria-pressed:border-primary aria-pressed:bg-highlight aria-pressed:text-highlight-foreground"
                onClick={() => update({ status: key, page: 1 })}
              >
                {label}
              </Button>
            </li>
          ))}
        </ul>
      </div>

      {requests.isPending && <AccountLoading>Đang tải yêu cầu…</AccountLoading>}
      {requests.isError && (
        <AccountFeedback error={requests.error} retry={() => void requests.refetch()} />
      )}

      {data && data.totalElements === 0 && (
        <Card>
          <CardContent className="grid justify-items-center gap-3 py-6 text-center">
            <IconTile icon={filtered ? Search : ClipboardList} />
            <h2 className="text-xl font-bold">
              {filtered ? 'Không tìm thấy yêu cầu phù hợp' : 'Bạn chưa có yêu cầu nào'}
            </h2>
            <p className="max-w-md text-sm text-muted-foreground">
              {filtered
                ? 'Thử từ khóa khác hoặc bỏ bộ lọc trạng thái.'
                : 'Mô tả việc cần sửa để đăng yêu cầu đầu tiên. Đăng yêu cầu hoàn toàn miễn phí.'}
            </p>
            {filtered ? (
              <Button
                variant="outline"
                onClick={() => {
                  setSearch('');
                  setParams(new URLSearchParams());
                }}
              >
                Xóa bộ lọc
              </Button>
            ) : (
              <Link to={REQUEST_ROUTES.create} className={buttonVariants({ variant: 'highlight' })}>
                <Plus aria-hidden="true" /> Đăng yêu cầu đầu tiên
              </Link>
            )}
          </CardContent>
        </Card>
      )}

      {data && data.items.length > 0 && (
        <>
          <p className="text-sm text-muted-foreground" role="status">
            {data.totalElements} yêu cầu
          </p>
          <ul className={cn('grid gap-3', requests.isPlaceholderData && 'opacity-60')}>
            {data.items.map((request) => (
              <li key={request.id}>
                <Link
                  to={REQUEST_ROUTES.detail(request.id)}
                  className="group grid gap-3 rounded-2xl border bg-card p-4 transition-colors outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-center sm:p-5"
                >
                  <div className="grid min-w-0 gap-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <RequestStatusBadge status={request.status} />
                      {request.progress?.actionRequired && (
                        <Badge variant="warning">
                          <BellRing aria-hidden="true" /> Cần bạn phản hồi
                        </Badge>
                      )}
                      <span className="text-xs font-semibold text-muted-foreground">
                        {request.category.name}
                      </span>
                    </div>
                    <h2 className="text-lg font-bold wrap-anywhere">{request.title}</h2>
                    <ul className="flex flex-wrap gap-x-4 gap-y-1 text-sm text-muted-foreground">
                      <li className="flex items-center gap-1.5">
                        <MapPin className="size-4 shrink-0" aria-hidden="true" />
                        {request.wardName}, {request.provinceName}
                      </li>
                      <li className="flex items-center gap-1.5">
                        <CalendarClock className="size-4 shrink-0" aria-hidden="true" />
                        {request.progress ? (
                          <span className="font-semibold text-foreground">
                            Hẹn{' '}
                            {appointmentLabel({
                              date: request.progress.appointmentDate,
                              time: request.progress.appointmentTime,
                            })}
                          </span>
                        ) : (
                          scheduleLabel(request.schedule)
                        )}
                      </li>
                      {request.progress && (
                        <li className="flex items-center gap-1.5">
                          <Wrench className="size-4 shrink-0" aria-hidden="true" />
                          {BOOKING_STATUS_LABEL[request.progress.bookingStatus]}
                        </li>
                      )}
                      {request.activeQuotationCount > 0 && (
                        <li className="flex items-center gap-1.5 font-semibold text-foreground">
                          <FileText className="size-4 shrink-0" aria-hidden="true" />
                          {request.activeQuotationCount} báo giá mới
                        </li>
                      )}
                      {request.attachmentCount > 0 && (
                        <li className="flex items-center gap-1.5">
                          <Paperclip className="size-4 shrink-0" aria-hidden="true" />
                          {request.attachmentCount} tệp
                        </li>
                      )}
                    </ul>
                  </div>
                  <div className="flex items-center justify-between gap-3 text-sm text-muted-foreground sm:justify-end">
                    <span>Đăng ngày {formatShortDate(request.createdAt)}</span>
                    <ChevronRight
                      className="size-5 transition-transform group-hover:translate-x-0.5 motion-reduce:transition-none motion-reduce:group-hover:translate-x-0"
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
                disabled={page <= 1 || requests.isFetching}
                onClick={() => update({ page: page - 1 })}
              >
                Trang trước
              </Button>
              <span className="text-sm text-muted-foreground">
                Trang {page}/{data.totalPages}
              </span>
              <Button
                variant="outline"
                disabled={page >= data.totalPages || requests.isFetching}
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
