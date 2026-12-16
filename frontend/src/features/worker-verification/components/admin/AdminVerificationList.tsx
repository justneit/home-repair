import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { AlertCircle, ChevronLeft, ChevronRight, Loader2, Search } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { getErrorMessage } from '@/features/auth/lib/error-messages';
import {
  serviceCategoriesApi,
  serviceCategoryKeys,
} from '@/features/service-categories/api/service-categories-api';
import {
  verificationKeys,
  workerVerificationApi,
} from '@/features/worker-verification/api/worker-verification-api';
import { VerificationStatusBadge } from '@/features/worker-verification/components/VerificationStatusBadge';
import { formatDateTime, STATUS_LABEL } from '@/features/worker-verification/lib/labels';
import type { AdminSearchParams } from '@/features/worker-verification/types/verification';

const PAGE_SIZE = 20;
const STATUS_FILTERS = ['PENDING', 'APPROVED', 'REJECTED', 'REVOKED'] as const;
type StatusFilter = (typeof STATUS_FILTERS)[number];

/** Filters live in the URL so the list survives reloads and the back button. */
function readParams(searchParams: URLSearchParams): AdminSearchParams {
  const status = searchParams.get('status');
  const categoryId = Number(searchParams.get('categoryId'));
  const page = Number(searchParams.get('page'));
  return {
    // Pending applications are the default work queue.
    status:
      status === 'ALL'
        ? undefined
        : STATUS_FILTERS.includes(status as StatusFilter)
          ? (status as StatusFilter)
          : 'PENDING',
    q: searchParams.get('q') || undefined,
    categoryId: categoryId > 0 ? categoryId : undefined,
    page: page > 0 ? page : 0,
    size: PAGE_SIZE,
  };
}

export function AdminVerificationList() {
  const [searchParams, setSearchParams] = useSearchParams();
  const params = readParams(searchParams);
  const [query, setQuery] = useState(params.q ?? '');

  const list = useQuery({
    queryKey: verificationKeys.adminList(params),
    queryFn: () => workerVerificationApi.adminSearch(params),
    placeholderData: keepPreviousData,
  });
  const { data: categories = [] } = useQuery({
    queryKey: serviceCategoryKeys.admin,
    queryFn: serviceCategoriesApi.listAll,
    staleTime: 60_000,
  });

  const update = (changes: Record<string, string | undefined>) => {
    const next = new URLSearchParams(searchParams);
    for (const [key, value] of Object.entries(changes)) {
      if (value) next.set(key, value);
      else next.delete(key);
    }
    if (!('page' in changes)) next.delete('page');
    setSearchParams(next);
  };

  const onSearch = (event: FormEvent) => {
    event.preventDefault();
    update({ q: query.trim() || undefined });
  };

  const page = list.data;
  const detailLink = (id: number) => ({
    pathname: `/admin/worker-verifications/${id}`,
    search: searchParams.toString() ? `?${searchParams.toString()}` : '',
  });

  return (
    <div className="grid gap-6">
      <div className="grid gap-4 rounded-2xl border bg-card p-4 sm:p-6 lg:grid-cols-[minmax(0,1fr)_12rem_14rem]">
        <form onSubmit={onSearch} className="grid gap-2" role="search">
          <Label htmlFor="verification-search">Tìm kiếm</Label>
          <div className="flex gap-2">
            <Input
              id="verification-search"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
              placeholder="Tên, email hoặc số điện thoại"
            />
            <Button type="submit" variant="outline">
              <Search aria-hidden="true" />
              <span className="sr-only sm:not-sr-only">Tìm</span>
            </Button>
          </div>
        </form>
        <div className="grid gap-2">
          <Label htmlFor="verification-status">Trạng thái</Label>
          <NativeSelect
            id="verification-status"
            value={params.status ?? 'ALL'}
            onChange={(event) => update({ status: event.target.value })}
          >
            {STATUS_FILTERS.map((status) => (
              <option key={status} value={status}>
                {STATUS_LABEL[status]}
              </option>
            ))}
            <option value="ALL">Tất cả</option>
          </NativeSelect>
        </div>
        <div className="grid gap-2">
          <Label htmlFor="verification-category">Danh mục</Label>
          <NativeSelect
            id="verification-category"
            value={params.categoryId ?? ''}
            onChange={(event) => update({ categoryId: event.target.value || undefined })}
          >
            <option value="">Tất cả danh mục</option>
            {categories.map((category) => (
              <option key={category.id} value={category.id}>
                {category.name}
              </option>
            ))}
          </NativeSelect>
        </div>
      </div>

      {list.isPending && (
        <p className="flex items-center gap-2 text-sm text-muted-foreground" role="status">
          <Loader2 className="size-4 animate-spin" aria-hidden="true" />
          Đang tải danh sách...
        </p>
      )}
      {list.isError && (
        <Alert variant="destructive" role="alert">
          <AlertCircle aria-hidden="true" />
          <p>{getErrorMessage(list.error)}</p>
        </Alert>
      )}

      {page && (
        <section aria-label="Danh sách hồ sơ" className="grid gap-4">
          <p className="text-sm text-muted-foreground" aria-live="polite">
            {page.totalElements} hồ sơ
          </p>
          {page.items.length === 0 ? (
            <p className="rounded-2xl border border-dashed bg-card p-10 text-center text-muted-foreground">
              Không có hồ sơ phù hợp.
            </p>
          ) : (
            <>
              {/* Table on larger screens */}
              <div className="hidden overflow-hidden rounded-2xl border bg-card md:block">
                <table className="w-full text-sm">
                  <thead className="border-b bg-background text-left text-xs tracking-wide text-muted-foreground uppercase">
                    <tr>
                      <th className="px-4 py-3 font-semibold">Thợ</th>
                      <th className="px-4 py-3 font-semibold">Danh mục</th>
                      <th className="px-4 py-3 font-semibold">Ngày gửi</th>
                      <th className="px-4 py-3 font-semibold">Trạng thái</th>
                      <th className="px-4 py-3">
                        <span className="sr-only">Thao tác</span>
                      </th>
                    </tr>
                  </thead>
                  <tbody className="divide-y">
                    {page.items.map((item) => (
                      <tr key={item.applicationId} className="transition-colors hover:bg-accent/60">
                        <td className="px-4 py-3">
                          <p className="font-medium">{item.fullName}</p>
                          <p className="text-muted-foreground">
                            {item.email} · {item.phoneNumber}
                          </p>
                        </td>
                        <td className="max-w-56 px-4 py-3 text-muted-foreground">
                          {item.serviceCategories.join(', ')}
                        </td>
                        <td className="px-4 py-3 whitespace-nowrap">
                          {formatDateTime(item.submittedAt)}
                        </td>
                        <td className="px-4 py-3">
                          <VerificationStatusBadge status={item.status} />
                        </td>
                        <td className="px-4 py-3 text-right">
                          <Link
                            to={detailLink(item.applicationId)}
                            className="rounded-full font-semibold text-primary underline-offset-4 outline-none hover:underline focus-visible:ring-[3px] focus-visible:ring-ring/40"
                          >
                            Xem hồ sơ<span className="sr-only"> của {item.fullName}</span>
                          </Link>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {/* Cards on phones */}
              <ul className="grid gap-3 md:hidden">
                {page.items.map((item) => (
                  <li key={item.applicationId}>
                    <Link
                      to={detailLink(item.applicationId)}
                      className="grid gap-2 rounded-2xl border bg-card p-4 text-sm transition-colors outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40"
                    >
                      <div className="flex items-start justify-between gap-2">
                        <span className="font-medium">{item.fullName}</span>
                        <VerificationStatusBadge status={item.status} />
                      </div>
                      <span className="break-all text-muted-foreground">
                        {item.email} · {item.phoneNumber}
                      </span>
                      <span className="text-muted-foreground">
                        {item.serviceCategories.join(', ')}
                      </span>
                      <span className="text-xs text-muted-foreground">
                        Gửi lúc {formatDateTime(item.submittedAt)}
                      </span>
                    </Link>
                  </li>
                ))}
              </ul>
            </>
          )}

          {page.totalPages > 1 && (
            <nav aria-label="Phân trang" className="flex items-center justify-between gap-3">
              <Button
                variant="outline"
                size="sm"
                disabled={page.page === 0}
                onClick={() => update({ page: String(page.page - 1) })}
              >
                <ChevronLeft aria-hidden="true" />
                Trước
              </Button>
              <span className="text-sm text-muted-foreground">
                Trang {page.page + 1}/{page.totalPages}
              </span>
              <Button
                variant="outline"
                size="sm"
                disabled={page.page + 1 >= page.totalPages}
                onClick={() => update({ page: String(page.page + 1) })}
              >
                Sau
                <ChevronRight aria-hidden="true" />
              </Button>
            </nav>
          )}
        </section>
      )}
    </div>
  );
}
