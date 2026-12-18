import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { QueryState, StatusBadge } from '@/features/admin/components/AdminBits';
import { DISPUTE_CATEGORY, DISPUTE_STATUS, label, toneOf } from '@/features/admin/labels';
import { disputeKeys, disputesApi, type Side } from '@/features/disputes/api';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { cn } from '@/lib/utils';
import { Pager } from '@/pages/admin/finance/shared';

const TABS = [
  { key: 'ACTIVE', label: 'Đang xử lý' },
  { key: '', label: 'Tất cả' },
];

/** The participant's dispute cases (customer or worker). */
export function DisputesPage({ side }: { side: Side }) {
  const [status, setStatus] = useState('ACTIVE');
  const [page, setPage] = useState(0);
  const list = useQuery({
    queryKey: disputeKeys.list(side, status, page),
    queryFn: () => disputesApi.list(side, status, page),
    placeholderData: keepPreviousData,
  });
  return (
    <div className="grid gap-6">
      <PageHeader
        title="Khiếu nại"
        description="Theo dõi khiếu nại của bạn, bổ sung trình bày và bằng chứng. Để mở khiếu nại mới, vào lịch hẹn liên quan và chọn “Gửi khiếu nại”."
      />
      <div className="flex gap-2" role="group" aria-label="Lọc khiếu nại">
        {TABS.map((tab) => (
          <button
            key={tab.key || 'all'}
            type="button"
            aria-pressed={status === tab.key}
            onClick={() => {
              setStatus(tab.key);
              setPage(0);
            }}
            className={cn(
              'inline-flex h-9 items-center rounded-full border px-4 text-sm font-semibold outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40',
              status === tab.key
                ? 'border-highlight bg-highlight text-highlight-foreground'
                : 'bg-card hover:bg-accent',
            )}
          >
            {tab.label}
          </button>
        ))}
      </div>
      <QueryState query={list} label="khiếu nại" />
      {list.data &&
        (list.data.items.length === 0 ? (
          <p className="rounded-2xl border bg-card p-6 text-sm text-muted-foreground">
            Bạn chưa có khiếu nại nào.
          </p>
        ) : (
          <ul className="grid gap-3">
            {list.data.items.map((item) => (
              <li key={item.id}>
                <Link
                  to={`/${side}/disputes/${item.id}`}
                  className="grid gap-2 rounded-2xl border bg-card p-4 outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40"
                >
                  <span className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-semibold">
                      #{item.id} · {DISPUTE_CATEGORY[item.category] ?? item.category}
                    </span>
                    <StatusBadge
                      label={label(DISPUTE_STATUS, item.status)}
                      tone={toneOf(DISPUTE_STATUS, item.status)}
                    />
                  </span>
                  <span className="text-sm text-muted-foreground">
                    {item.title} · lịch #{item.bookingId} ·{' '}
                    {item.openedByMe ? 'bạn mở' : 'bên kia mở'} · {formatDateTime(item.createdAt)}
                  </span>
                  {item.evidenceRequestedFromMe && (
                    <span className="text-sm font-medium text-warning-strong">
                      Cần bạn bổ sung thông tin
                      {item.evidenceDueAt ? ` trước ${formatDateTime(item.evidenceDueAt)}` : ''}
                    </span>
                  )}
                </Link>
              </li>
            ))}
          </ul>
        ))}
      {list.data && (
        <Pager page={list.data.page} totalPages={list.data.totalPages} onPage={setPage} />
      )}
    </div>
  );
}
