import { keepPreviousData, useQuery } from '@tanstack/react-query';
import {
  BellRing,
  CalendarDays,
  ChevronLeft,
  ChevronRight,
  List,
  MapPin,
  Search,
  UserRound,
} from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { PageHeader } from '@/components/PageHeader';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { bookingKeys, workerBookingsApi } from '@/features/bookings/api/bookings-api';
import { BookingStatusBadge } from '@/features/bookings/components/BookingStatusBadge';
import {
  BOOKING_STATUS_LABEL,
  CLOSURE_REASON_LABEL,
  timeRange,
  vietnamToday,
} from '@/features/bookings/lib/labels';
import type {
  BookingScope,
  BookingStatus,
  WorkerBookingListParams,
  WorkerBookingSummary,
} from '@/features/bookings/types';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { WORKER_ROUTES } from '@/features/quotations/worker-routes';
import { formatCalendarDate, formatMoney } from '@/features/service-requests/lib/labels';
import { cn } from '@/lib/utils';

const PAGE_SIZE = 20;
const SCOPES: { value: Exclude<BookingScope, 'ALL'>; label: string; statuses: BookingStatus[] }[] =
  [
    // Mirrors BookingStatus.UPCOMING/ACTIVE/HISTORY on the server.
    { value: 'UPCOMING', label: 'Sắp tới', statuses: ['CONFIRMED'] },
    {
      value: 'ACTIVE',
      label: 'Đang thực hiện',
      statuses: ['ON_THE_WAY', 'ARRIVED', 'IN_PROGRESS', 'AWAITING_CONFIRMATION'],
    },
    {
      value: 'HISTORY',
      label: 'Lịch sử',
      statuses: ['AWAITING_PAYMENT', 'COMPLETED', 'CANCELLED', 'TERMINATED', 'DISPUTED'],
    },
  ];
const WEEKDAYS = ['T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'CN'];

/** The worker's schedule: upcoming, active and past bookings as a list or a month calendar. */
export function WorkerBookingsPage() {
  const [params, setParams] = useSearchParams();
  const view = params.get('view') === 'calendar' ? 'calendar' : 'list';
  const scope = SCOPES.find(({ value }) => value === params.get('scope')) ?? SCOPES[0];
  const status = scope.statuses.find((value) => value === params.get('status'));
  const q = params.get('q')?.trim() ?? '';
  const page = Math.max(Number.parseInt(params.get('page') ?? '1', 10) || 1, 1);
  const [search, setSearch] = useState(q);
  const overview = useQuery({
    queryKey: bookingKeys.workerOverview,
    queryFn: workerBookingsApi.overview,
  });

  function update(next: Record<string, string | undefined>) {
    const merged = new URLSearchParams(params);
    for (const [key, value] of Object.entries(next)) {
      if (value) merged.set(key, value);
      else merged.delete(key);
    }
    if (!('page' in next)) merged.delete('page');
    setParams(merged);
  }

  function handleSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    update({ q: search.trim() || undefined });
  }

  const counts = overview.data;

  return (
    <section className="mx-auto grid w-full max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <PageHeader
        title="Lịch hẹn"
        description="Các việc đã được khách hàng chọn: lịch làm việc, tiến độ và thu nhập ước tính."
      />

      <dl className="grid grid-cols-2 gap-3 lg:grid-cols-4">
        <Stat label="Hôm nay" value={counts?.today} strong />
        <Stat label="Sắp tới" value={counts?.upcoming} />
        <Stat label="Đang thực hiện" value={counts?.active} />
        <Stat label="Lịch sử" value={counts?.history} />
      </dl>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <ul aria-label="Chế độ xem" className="flex gap-2">
          <li>
            <Button
              variant="outline"
              aria-pressed={view === 'list'}
              className="aria-pressed:border-primary aria-pressed:bg-highlight aria-pressed:text-highlight-foreground"
              onClick={() => update({ view: undefined })}
            >
              <List aria-hidden="true" /> Danh sách
            </Button>
          </li>
          <li>
            <Button
              variant="outline"
              aria-pressed={view === 'calendar'}
              className="aria-pressed:border-primary aria-pressed:bg-highlight aria-pressed:text-highlight-foreground"
              onClick={() => update({ view: 'calendar' })}
            >
              <CalendarDays aria-hidden="true" /> Lịch tháng
            </Button>
          </li>
        </ul>
      </div>

      {view === 'list' ? (
        <>
          <nav aria-label="Nhóm lịch hẹn">
            <ul className="flex flex-wrap gap-2">
              {SCOPES.map(({ value, label }) => (
                <li key={value}>
                  <Button
                    variant="outline"
                    aria-pressed={scope.value === value}
                    className="aria-pressed:border-primary aria-pressed:bg-highlight aria-pressed:text-highlight-foreground"
                    onClick={() => update({ scope: value, status: undefined })}
                  >
                    {label}
                  </Button>
                </li>
              ))}
            </ul>
          </nav>
          <div className="grid gap-3 md:grid-cols-[minmax(0,1fr)_16rem]">
            <form role="search" onSubmit={handleSearch} className="flex gap-2">
              <label htmlFor="booking-search" className="sr-only">
                Tìm theo tên việc hoặc khách hàng
              </label>
              <Input
                id="booking-search"
                type="search"
                value={search}
                maxLength={100}
                placeholder="Tìm theo tên việc hoặc khách hàng"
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
            <div>
              <label htmlFor="booking-status" className="sr-only">
                Lọc theo trạng thái
              </label>
              <NativeSelect
                id="booking-status"
                value={status ?? ''}
                onChange={(event) => update({ status: event.target.value || undefined })}
              >
                <option value="">Mọi trạng thái</option>
                {scope.statuses.map((value) => (
                  <option key={value} value={value}>
                    {BOOKING_STATUS_LABEL[value]}
                  </option>
                ))}
              </NativeSelect>
            </div>
          </div>
          <BookingList
            params={{
              scope: scope.value,
              status: status ? [status] : undefined,
              q,
              page: page - 1,
              size: PAGE_SIZE,
            }}
            filtered={Boolean(q || status)}
            onPage={(next) => update({ page: next > 1 ? String(next) : undefined })}
            onClear={() => {
              setSearch('');
              update({ q: undefined, status: undefined });
            }}
          />
        </>
      ) : (
        <MonthCalendar
          month={params.get('month')}
          selected={params.get('day')}
          onChange={(next) => update(next)}
        />
      )}
    </section>
  );
}

function Stat({ label, value, strong }: { label: string; value?: number; strong?: boolean }) {
  return (
    <div
      className={cn(
        'grid gap-1 rounded-2xl border p-4',
        strong ? 'border-primary bg-primary text-primary-foreground' : 'bg-card',
      )}
    >
      <dt className={cn('text-sm', strong ? 'text-primary-foreground' : 'text-muted-foreground')}>
        {label}
      </dt>
      <dd className="text-2xl font-bold tabular-nums">{value ?? '–'}</dd>
    </div>
  );
}

function BookingList({
  params,
  filtered,
  onPage,
  onClear,
}: {
  params: WorkerBookingListParams;
  filtered: boolean;
  onPage: (page: number) => void;
  onClear: () => void;
}) {
  const bookings = useQuery({
    queryKey: bookingKeys.workerList(params),
    queryFn: () => workerBookingsApi.list(params),
    placeholderData: keepPreviousData,
  });
  const data = bookings.data;
  const page = params.page + 1;

  if (bookings.isPending) return <AccountLoading>Đang tải lịch hẹn…</AccountLoading>;
  if (bookings.isError)
    return <AccountFeedback error={bookings.error} retry={() => void bookings.refetch()} />;
  if (!data) return null;
  if (data.totalElements === 0) {
    return (
      <Card>
        <CardContent className="grid justify-items-center gap-3 py-6 text-center">
          <IconTile icon={filtered ? Search : CalendarDays} />
          <h2 className="text-xl font-bold">
            {filtered ? 'Không tìm thấy lịch hẹn phù hợp' : 'Chưa có lịch hẹn nào ở đây'}
          </h2>
          <p className="max-w-md text-sm text-muted-foreground">
            {filtered
              ? 'Thử từ khóa khác hoặc bỏ bộ lọc trạng thái.'
              : 'Khi khách hàng chọn báo giá của bạn, lịch hẹn được xác nhận và xuất hiện tại đây.'}
          </p>
          {filtered ? (
            <Button variant="outline" onClick={onClear}>
              Xóa bộ lọc
            </Button>
          ) : (
            <Link
              to={WORKER_ROUTES.jobs}
              className="text-sm font-semibold text-primary underline-offset-4 outline-none hover:underline focus-visible:ring-[3px] focus-visible:ring-ring/40"
            >
              Tìm việc phù hợp
            </Link>
          )}
        </CardContent>
      </Card>
    );
  }
  return (
    <>
      <p className="text-sm text-muted-foreground" role="status">
        {data.totalElements} lịch hẹn
      </p>
      <ul className={cn('grid gap-3', bookings.isPlaceholderData && 'opacity-60')}>
        {data.items.map((booking) => (
          <li key={booking.id}>
            <BookingCard booking={booking} />
          </li>
        ))}
      </ul>
      {data.totalPages > 1 && (
        <nav aria-label="Phân trang" className="flex items-center justify-between gap-3">
          <Button
            variant="outline"
            disabled={page <= 1 || bookings.isFetching}
            onClick={() => onPage(page - 1)}
          >
            Trang trước
          </Button>
          <span className="text-sm text-muted-foreground">
            Trang {page}/{data.totalPages}
          </span>
          <Button
            variant="outline"
            disabled={page >= data.totalPages || bookings.isFetching}
            onClick={() => onPage(page + 1)}
          >
            Trang sau
          </Button>
        </nav>
      )}
    </>
  );
}

function BookingCard({
  booking,
  heading: Heading = 'h2',
}: {
  booking: WorkerBookingSummary;
  heading?: 'h2' | 'h3';
}) {
  return (
    <Link
      to={WORKER_ROUTES.booking(booking.id)}
      className="group grid gap-3 rounded-2xl border bg-card p-4 transition-colors outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40 sm:grid-cols-[8rem_minmax(0,1fr)_auto] sm:items-center sm:p-5"
    >
      <div className="grid gap-0.5">
        <span className="text-lg font-bold tabular-nums">
          {booking.appointment.time.slice(0, 5)}
        </span>
        <span className="text-sm text-muted-foreground">
          {formatCalendarDate(booking.appointment.date)}
        </span>
      </div>
      <div className="grid min-w-0 gap-2">
        <div className="flex flex-wrap items-center gap-2">
          <BookingStatusBadge status={booking.status} />
          {booking.adjustmentPending && (
            <Badge variant="warning">
              <BellRing aria-hidden="true" /> Chờ duyệt giá
            </Badge>
          )}
          {booking.reschedulePending && (
            <Badge variant="warning">
              <BellRing aria-hidden="true" /> Đề xuất đổi lịch
            </Badge>
          )}
          <span className="text-xs font-semibold text-muted-foreground">
            {booking.category.name}
          </span>
        </div>
        <Heading className="text-lg font-bold wrap-anywhere">{booking.title}</Heading>
        <ul className="flex flex-wrap gap-x-4 gap-y-1 text-sm text-muted-foreground">
          <li className="flex items-center gap-1.5">
            <MapPin className="size-4 shrink-0" aria-hidden="true" />
            <span className="wrap-anywhere">
              {booking.streetAddress ? `${booking.streetAddress}, ` : ''}
              {booking.wardName}, {booking.provinceName}
            </span>
          </li>
          {booking.contactName && (
            <li className="flex items-center gap-1.5">
              <UserRound className="size-4 shrink-0" aria-hidden="true" />
              {booking.contactName}
            </li>
          )}
          <li>{timeRange(booking.appointment)}</li>
        </ul>
        {booking.closureReason && (
          <p className="text-sm">{CLOSURE_REASON_LABEL[booking.closureReason]}</p>
        )}
      </div>
      <div className="grid gap-0.5 text-sm sm:text-right">
        <span className="font-bold tabular-nums">{formatMoney(booking.total)}</span>
        <span className="text-muted-foreground">
          Nhận ước tính {formatMoney(booking.estimatedProceeds)}
        </span>
      </div>
    </Link>
  );
}

/** Month grid in Vietnam time; selecting a day lists its bookings. */
function MonthCalendar({
  month,
  selected,
  onChange,
}: {
  month: string | null;
  selected: string | null;
  onChange: (next: Record<string, string | undefined>) => void;
}) {
  const today = vietnamToday();
  const current = month && /^\d{4}-\d{2}$/u.test(month) ? month : today.slice(0, 7);
  const [year, monthIndex] = current.split('-').map(Number);
  const first = `${current}-01`;
  const daysInMonth = new Date(Date.UTC(year, monthIndex, 0)).getUTCDate();
  const last = `${current}-${String(daysInMonth).padStart(2, '0')}`;
  const offset = (new Date(`${first}T00:00:00Z`).getUTCDay() + 6) % 7;
  const params: WorkerBookingListParams = {
    scope: 'ALL',
    from: first,
    to: last,
    page: 0,
    size: 100,
  };
  const bookings = useQuery({
    queryKey: bookingKeys.workerList(params),
    queryFn: () => workerBookingsApi.list(params),
    placeholderData: keepPreviousData,
  });
  const byDay = new Map<string, WorkerBookingSummary[]>();
  for (const booking of bookings.data?.items ?? []) {
    byDay.set(booking.appointment.date, [...(byDay.get(booking.appointment.date) ?? []), booking]);
  }
  const day = selected?.startsWith(current)
    ? selected
    : current === today.slice(0, 7)
      ? today
      : first;
  const dayItems = byDay.get(day) ?? [];
  const shift = (delta: number) => {
    const date = new Date(Date.UTC(year, monthIndex - 1 + delta, 1));
    onChange({ month: date.toISOString().slice(0, 7), day: undefined });
  };
  const title = new Intl.DateTimeFormat('vi-VN', {
    month: 'long',
    year: 'numeric',
    timeZone: 'UTC',
  }).format(new Date(`${first}T00:00:00Z`));

  return (
    <div className="grid gap-4">
      <div className="flex items-center justify-between gap-3">
        <Button variant="outline" size="icon" aria-label="Tháng trước" onClick={() => shift(-1)}>
          <ChevronLeft aria-hidden="true" />
        </Button>
        <h2 className="text-lg font-bold capitalize" aria-live="polite">
          {title}
        </h2>
        <Button variant="outline" size="icon" aria-label="Tháng sau" onClick={() => shift(1)}>
          <ChevronRight aria-hidden="true" />
        </Button>
      </div>
      {bookings.isError && (
        <AccountFeedback error={bookings.error} retry={() => void bookings.refetch()} />
      )}
      <div
        className={cn(
          'grid gap-1 rounded-2xl border bg-card p-2 sm:gap-2 sm:p-3',
          bookings.isFetching && 'opacity-60',
        )}
      >
        <div aria-hidden="true" className="grid grid-cols-7 gap-1 sm:gap-2">
          {WEEKDAYS.map((weekday) => (
            <span
              key={weekday}
              className="py-1 text-center text-xs font-semibold text-muted-foreground"
            >
              {weekday}
            </span>
          ))}
        </div>
        <ol aria-label={`Các ngày trong ${title}`} className="grid grid-cols-7 gap-1 sm:gap-2">
          {Array.from({ length: daysInMonth }, (_, index) => {
            const date = `${current}-${String(index + 1).padStart(2, '0')}`;
            const count = byDay.get(date)?.length ?? 0;
            const active = date === day;
            return (
              <li key={date} style={index === 0 ? { gridColumnStart: offset + 1 } : undefined}>
                <button
                  type="button"
                  aria-pressed={active}
                  aria-label={`${formatCalendarDate(date)}: ${count} lịch hẹn`}
                  onClick={() => onChange({ month: current, day: date })}
                  className={cn(
                    'grid min-h-12 w-full content-start justify-items-center gap-1 rounded-xl border p-1 text-sm outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40 sm:min-h-16',
                    active
                      ? 'border-primary bg-highlight text-highlight-foreground'
                      : date === today
                        ? 'border-primary'
                        : 'border-transparent',
                  )}
                >
                  <span className="font-semibold tabular-nums">{index + 1}</span>
                  {count > 0 && (
                    <span
                      className={cn(
                        'rounded-full px-1.5 text-xs font-bold tabular-nums',
                        active
                          ? 'bg-primary text-primary-foreground'
                          : 'bg-secondary text-foreground',
                      )}
                    >
                      {count}
                    </span>
                  )}
                </button>
              </li>
            );
          })}
        </ol>
      </div>
      <section aria-labelledby="day-title" className="grid gap-3">
        <h2 id="day-title" className="text-lg font-bold">
          {formatCalendarDate(day)}
        </h2>
        {bookings.isPending ? (
          <AccountLoading>Đang tải lịch hẹn…</AccountLoading>
        ) : dayItems.length === 0 ? (
          <p className="text-sm text-muted-foreground">Không có lịch hẹn trong ngày này.</p>
        ) : (
          <ul className="grid gap-3">
            {dayItems.map((booking) => (
              <li key={booking.id}>
                <BookingCard booking={booking} heading="h3" />
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}
