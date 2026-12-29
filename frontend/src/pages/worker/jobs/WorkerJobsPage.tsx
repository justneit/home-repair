import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { BriefcaseBusiness, Search } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { PageHeader } from '@/components/PageHeader';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { jobsApi, quotationKeys } from '@/features/quotations/api/quotations-api';
import { EligibilityNotice } from '@/features/quotations/components/EligibilityNotice';
import { JobCard } from '@/features/quotations/components/JobCard';
import { JOB_SORT_OPTIONS, QUOTED_OPTIONS } from '@/features/quotations/lib/labels';
import type { JobListParams, JobSort, QuotedFilter } from '@/features/quotations/types';
import { SCHEDULE_OPTIONS } from '@/features/service-requests/lib/labels';
import type { ScheduleType } from '@/features/service-requests/types';
import { cn } from '@/lib/utils';

const PAGE_SIZE = 10;

function pick<T extends string>(value: string | null, options: { value: T }[], fallback: T) {
  return options.find((option) => option.value === value)?.value ?? fallback;
}

export function WorkerJobsPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get('q')?.trim() ?? '';
  const categoryId = Number(params.get('category')) || undefined;
  const scheduleType = SCHEDULE_OPTIONS.find(({ value }) => value === params.get('schedule'))
    ?.value as ScheduleType | undefined;
  const quoted = pick<QuotedFilter>(params.get('quoted'), QUOTED_OPTIONS, 'ALL');
  const sort = pick<JobSort>(params.get('sort'), JOB_SORT_OPTIONS, 'RECOMMENDED');
  const page = Math.max(Number.parseInt(params.get('page') ?? '1', 10) || 1, 1);
  const [search, setSearch] = useState(q);

  const eligibility = useQuery({
    queryKey: quotationKeys.eligibility,
    queryFn: jobsApi.eligibility,
  });
  const listParams: JobListParams = {
    q,
    categoryId,
    scheduleType,
    quoted,
    sort,
    page: page - 1,
    size: PAGE_SIZE,
  };
  const jobs = useQuery({
    queryKey: quotationKeys.jobList(listParams),
    queryFn: () => jobsApi.list(listParams),
    placeholderData: keepPreviousData,
  });
  const filtered = Boolean(q || categoryId || scheduleType || quoted !== 'ALL');

  function update(next: Record<string, string | number | undefined>) {
    const merged: Record<string, string | number | undefined> = {
      q,
      category: categoryId,
      schedule: scheduleType,
      quoted: quoted === 'ALL' ? undefined : quoted,
      sort: sort === 'RECOMMENDED' ? undefined : sort,
      page,
      ...next,
    };
    const query = new URLSearchParams();
    for (const [key, value] of Object.entries(merged)) {
      if (value === undefined || value === '' || (key === 'page' && value === 1)) continue;
      if ((key === 'quoted' && value === 'ALL') || (key === 'sort' && value === 'RECOMMENDED'))
        continue;
      query.set(key, String(value));
    }
    setParams(query);
  }

  function handleSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    update({ q: search.trim(), page: 1 });
  }

  const data = jobs.data;

  return (
    <section className="mx-auto grid w-full max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <PageHeader
        eyebrow="Khu vực thợ"
        title="Tìm việc"
        description="Yêu cầu đang mở thuộc dịch vụ và khu vực bạn đã đăng ký. Địa chỉ chính xác và liên hệ của khách chỉ hiển thị khi bạn được chọn."
      />
      {eligibility.data && <EligibilityNotice eligibility={eligibility.data} />}
      {eligibility.data?.eligible && eligibility.data.serviceAreas.length > 0 && (
        <p className="text-sm text-muted-foreground">
          Khu vực phục vụ: {eligibility.data.serviceAreas.map(({ name }) => name).join('; ')}
        </p>
      )}

      <div className="grid gap-3">
        <form role="search" onSubmit={handleSearch} className="flex gap-2">
          <label htmlFor="job-search" className="sr-only">
            Tìm theo tiêu đề hoặc mô tả
          </label>
          <Input
            id="job-search"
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
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <Filter label="Dịch vụ" id="job-category">
            <NativeSelect
              id="job-category"
              value={categoryId ?? ''}
              onChange={(event) => update({ category: event.target.value || undefined, page: 1 })}
            >
              <option value="">Tất cả dịch vụ của tôi</option>
              {eligibility.data?.categories.map(({ id, name }) => (
                <option key={id} value={id}>
                  {name}
                </option>
              ))}
            </NativeSelect>
          </Filter>
          <Filter label="Thời gian mong muốn" id="job-schedule">
            <NativeSelect
              id="job-schedule"
              value={scheduleType ?? ''}
              onChange={(event) => update({ schedule: event.target.value || undefined, page: 1 })}
            >
              <option value="">Mọi thời gian</option>
              {SCHEDULE_OPTIONS.map(({ value, label }) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </NativeSelect>
          </Filter>
          <Filter label="Báo giá của tôi" id="job-quoted">
            <NativeSelect
              id="job-quoted"
              value={quoted}
              onChange={(event) => update({ quoted: event.target.value, page: 1 })}
            >
              {QUOTED_OPTIONS.map(({ value, label }) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </NativeSelect>
          </Filter>
          <Filter label="Sắp xếp" id="job-sort">
            <NativeSelect
              id="job-sort"
              value={sort}
              onChange={(event) => update({ sort: event.target.value, page: 1 })}
            >
              {JOB_SORT_OPTIONS.map(({ value, label }) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </NativeSelect>
          </Filter>
        </div>
      </div>

      {jobs.isPending && <AccountLoading>Đang tải việc phù hợp…</AccountLoading>}
      {jobs.isError && <AccountFeedback error={jobs.error} retry={() => void jobs.refetch()} />}

      {data && data.totalElements === 0 && (
        <Card>
          <CardContent className="grid justify-items-center gap-3 py-6 text-center">
            <IconTile icon={filtered ? Search : BriefcaseBusiness} />
            <h2 className="text-xl font-bold">
              {filtered ? 'Không có việc khớp bộ lọc' : 'Chưa có yêu cầu phù hợp'}
            </h2>
            <p className="max-w-md text-sm text-muted-foreground">
              {filtered
                ? 'Thử từ khóa khác hoặc bỏ bớt bộ lọc.'
                : 'Yêu cầu mới trong dịch vụ và khu vực của bạn sẽ xuất hiện tại đây.'}
            </p>
            {filtered && (
              <Button
                variant="outline"
                onClick={() => {
                  setSearch('');
                  setParams(new URLSearchParams());
                }}
              >
                Xóa bộ lọc
              </Button>
            )}
          </CardContent>
        </Card>
      )}

      {data && data.items.length > 0 && (
        <>
          <p className="text-sm text-muted-foreground" role="status">
            {data.totalElements} yêu cầu phù hợp
          </p>
          <ul className={cn('grid gap-3 lg:grid-cols-2', jobs.isPlaceholderData && 'opacity-60')}>
            {data.items.map((job) => (
              <li key={job.id} className="grid">
                <JobCard job={job} />
              </li>
            ))}
          </ul>
          {data.totalPages > 1 && (
            <nav aria-label="Phân trang" className="flex items-center justify-between gap-3">
              <Button
                variant="outline"
                disabled={page <= 1 || jobs.isFetching}
                onClick={() => update({ page: page - 1 })}
              >
                Trang trước
              </Button>
              <span className="text-sm text-muted-foreground">
                Trang {page}/{data.totalPages}
              </span>
              <Button
                variant="outline"
                disabled={page >= data.totalPages || jobs.isFetching}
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

function Filter({ id, label, children }: { id: string; label: string; children: React.ReactNode }) {
  return (
    <div className="grid gap-1.5">
      <label htmlFor={id} className="text-sm font-semibold">
        {label}
      </label>
      {children}
    </div>
  );
}
