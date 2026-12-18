import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { adminApi, adminKeys, type DisputeFilter } from '@/features/admin/api';
import { Field, QueryState, StatusBadge } from '@/features/admin/components/AdminBits';
import {
  DISPUTE_CATEGORY,
  DISPUTE_STATUS,
  label,
  ROLE_LABEL,
  toneOf,
} from '@/features/admin/labels';
import { DataTable } from '@/features/finance/components/FinanceBits';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { cn } from '@/lib/utils';
import { Pager } from '@/pages/admin/finance/shared';

const TABS = [
  { key: 'ACTIVE', label: 'Đang xử lý' },
  { key: 'OPEN', label: 'Mới' },
  { key: 'AWAITING_EVIDENCE', label: 'Chờ bằng chứng' },
  { key: 'RESOLVED', label: 'Đã kết luận' },
  { key: 'CLOSED', label: 'Đã đóng' },
  { key: '', label: 'Tất cả' },
];

export function AdminDisputesPage() {
  const [params] = useSearchParams();
  const [filter, setFilter] = useState<DisputeFilter>({
    page: 0,
    status: params.get('status') ?? 'ACTIVE',
  });
  const [draft, setDraft] = useState(filter);
  const cases = useQuery({
    queryKey: adminKeys.disputes(filter),
    queryFn: () => adminApi.disputes(filter),
    placeholderData: keepPreviousData,
  });
  function submit(event: FormEvent) {
    event.preventDefault();
    setFilter({ ...draft, status: filter.status, page: 0 });
  }
  const counts = cases.data?.counts ?? {};
  const active = (counts.OPEN ?? 0) + (counts.UNDER_REVIEW ?? 0) + (counts.AWAITING_EVIDENCE ?? 0);
  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Vận hành dịch vụ"
        title="Khiếu nại"
        description="Hồ sơ khiếu nại của khách hàng và thợ, gồm cả tranh chấp hoàn thành và tranh chấp thanh toán. Không mặc định bên nào có lỗi."
      />
      <nav aria-label="Trạng thái khiếu nại" className="-mx-1 overflow-x-auto pb-1">
        <ul className="flex w-max gap-2 px-1">
          {TABS.map((tab) => {
            const selected = (filter.status ?? '') === tab.key;
            const count = tab.key === 'ACTIVE' ? active : tab.key ? counts[tab.key] : undefined;
            return (
              <li key={tab.key || 'all'}>
                <button
                  type="button"
                  aria-pressed={selected}
                  onClick={() => setFilter({ ...filter, status: tab.key || undefined, page: 0 })}
                  className={cn(
                    'inline-flex h-9 items-center gap-2 rounded-full border px-4 text-sm font-semibold whitespace-nowrap outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40',
                    selected
                      ? 'border-highlight bg-highlight text-highlight-foreground'
                      : 'bg-card hover:bg-accent',
                  )}
                >
                  {tab.label}
                  {count !== undefined && <span className="tabular-nums opacity-80">{count}</span>}
                </button>
              </li>
            );
          })}
        </ul>
      </nav>
      <form
        onSubmit={submit}
        aria-label="Bộ lọc khiếu nại"
        className="flex flex-wrap items-end gap-3 rounded-2xl border bg-card p-4"
      >
        <Field label="Tìm kiếm">
          {(id) => (
            <Input
              id={id}
              value={draft.q ?? ''}
              placeholder="Mã, tiêu đề, tên"
              onChange={(event) => setDraft({ ...draft, q: event.target.value })}
            />
          )}
        </Field>
        <Field label="Loại">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.category ?? ''}
              onChange={(event) => setDraft({ ...draft, category: event.target.value })}
            >
              <option value="">Tất cả</option>
              {Object.entries(DISPUTE_CATEGORY).map(([key, text]) => (
                <option key={key} value={key}>
                  {text}
                </option>
              ))}
            </NativeSelect>
          )}
        </Field>
        <Field label="Người mở">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.openedBy ?? ''}
              onChange={(event) => setDraft({ ...draft, openedBy: event.target.value })}
            >
              <option value="">Tất cả</option>
              <option value="CUSTOMER">Khách hàng</option>
              <option value="WORKER">Thợ</option>
            </NativeSelect>
          )}
        </Field>
        <label className="flex min-h-10 items-center gap-2 text-sm">
          <input
            type="checkbox"
            className="size-4 accent-primary"
            checked={draft.mine ?? false}
            onChange={(event) => setDraft({ ...draft, mine: event.target.checked })}
          />
          Hồ sơ tôi phụ trách
        </label>
        <Button type="submit">Lọc</Button>
      </form>
      <QueryState query={cases} label="khiếu nại" />
      {cases.data && (
        <>
          <DataTable
            rows={cases.data.page.items}
            rowKey={(row) => row.id}
            empty="Không có hồ sơ phù hợp."
            columns={[
              {
                header: 'Hồ sơ',
                cell: (row) => (
                  <Link
                    to={`/admin/disputes/${row.id}`}
                    className="grid gap-0.5 font-semibold text-primary hover:underline"
                  >
                    #{row.id} · {DISPUTE_CATEGORY[row.category] ?? row.category}
                    <span className="text-xs font-normal text-muted-foreground">
                      Lịch #{row.bookingId} · {row.title}
                    </span>
                  </Link>
                ),
              },
              {
                header: 'Các bên',
                cell: (row) => (
                  <span className="grid gap-0.5 text-xs">
                    <span>KH: {row.customerName}</span>
                    <span>Thợ: {row.workerName}</span>
                    <span className="text-muted-foreground">
                      Mở bởi {ROLE_LABEL[row.openedByRole]?.toLowerCase()}
                    </span>
                  </span>
                ),
              },
              {
                header: 'Trạng thái',
                cell: (row) => (
                  <span className="flex flex-wrap gap-1">
                    <StatusBadge
                      label={label(DISPUTE_STATUS, row.status)}
                      tone={toneOf(DISPUTE_STATUS, row.status)}
                    />
                    {row.serviceSuspended && row.status !== 'CLOSED' && (
                      <StatusBadge label="Dịch vụ tạm dừng" tone="info" />
                    )}
                    {row.paymentHeld && <StatusBadge label="Giữ thanh toán" tone="info" />}
                    {row.evidenceOverdue && (
                      <StatusBadge label="Quá hạn bổ sung" tone="destructive" />
                    )}
                  </span>
                ),
              },
              { header: 'Phụ trách', cell: (row) => row.assignedAdmin ?? '—' },
              { header: 'Mở lúc', cell: (row) => formatDateTime(row.createdAt) },
            ]}
          />
          <Pager
            page={cases.data.page.page}
            totalPages={cases.data.page.totalPages}
            onPage={(page) => setFilter((current) => ({ ...current, page }))}
          />
        </>
      )}
    </div>
  );
}
