import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell } from 'lucide-react';
import { useEffect, useId, useRef, useState } from 'react';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Button, buttonVariants } from '@/components/ui/button';
import { UnreadBadge } from '@/features/chat/ChatLinks';
import type { CursorPage } from '@/features/chat/chat-api';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { cn } from '@/lib/utils';
import { apiClient } from '@/services/api-client';

type Notice = {
  id: number;
  title: string;
  destination: string | null;
  createdAt: string;
  readAt: string | null;
};
type Filter = 'ALL' | 'UNREAD' | 'READ';

const base = '/v1/notifications';
const labels: Record<Filter, string> = { ALL: 'Tất cả', UNREAD: 'Chưa đọc', READ: 'Đã đọc' };

function useNotifications(filter: Filter, enabled = true) {
  const user = useAuth().user;
  return useInfiniteQuery({
    queryKey: ['notifications', 'history', user?.id, filter],
    initialPageParam: 0,
    queryFn: ({ pageParam }) =>
      apiClient
        .get<CursorPage<Notice>>(base, {
          params: { filter, before: pageParam },
        })
        .then(({ data }) => data),
    getNextPageParam: (page) => page.next ?? undefined,
    enabled: enabled && !!user,
    refetchInterval: 30000,
  });
}

function useMarkRead() {
  const queries = useQueryClient();
  return useMutation({
    mutationFn: (id?: number) => apiClient.put(id ? `${base}/${id}/read` : `${base}/read`),
    onSuccess: () => queries.invalidateQueries({ queryKey: ['notifications'] }),
  });
}

export function NotificationBell({
  inverted = false,
  sidebar = false,
}: {
  inverted?: boolean;
  sidebar?: boolean;
}) {
  const user = useAuth().user;
  const [open, setOpen] = useState(false);
  const panelId = useId();
  const container = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const recent = useNotifications('ALL', open);
  const mark = useMarkRead();
  const count = useQuery({
    queryKey: ['notifications', 'unread', user?.id],
    queryFn: () =>
      apiClient.get<{ unread: number }>(`${base}/unread`).then(({ data }) => data.unread),
    enabled: !!user,
    refetchInterval: 30000,
  });
  useEffect(() => {
    if (!open) return;
    const outside = (event: PointerEvent) => {
      if (!container.current?.contains(event.target as Node)) setOpen(false);
    };
    const escape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpen(false);
        trigger.current?.focus();
      }
    };
    document.addEventListener('pointerdown', outside);
    document.addEventListener('keydown', escape);
    return () => {
      document.removeEventListener('pointerdown', outside);
      document.removeEventListener('keydown', escape);
    };
  }, [open]);
  if (!user) return null;
  const rows = recent.data?.pages[0]?.items.slice(0, 6) ?? [];
  return (
    <div ref={container} className="relative">
      <Button
        ref={trigger}
        variant="ghost"
        size="icon"
        aria-label={count.data ? `Thông báo, ${count.data} chưa đọc` : 'Thông báo'}
        aria-expanded={open}
        aria-controls={panelId}
        onClick={() => setOpen((value) => !value)}
        className={cn(
          'relative',
          inverted &&
            'text-primary-foreground hover:bg-primary-hover hover:text-primary-foreground',
        )}
      >
        <Bell aria-hidden="true" />
        <UnreadBadge count={count.data ?? 0} />
      </Button>
      {open && (
        <section
          id={panelId}
          aria-label="Thông báo gần đây"
          className={cn(
            'fixed inset-x-3 top-17 z-50 rounded-2xl border bg-card p-3 text-card-foreground shadow-lg sm:w-88',
            sidebar
              ? 'sm:right-auto'
              : 'sm:absolute sm:inset-x-auto sm:top-full sm:right-0 sm:mt-1',
          )}
        >
          <div className="flex flex-wrap items-center justify-between gap-1 border-b pb-2">
            <h2 className="text-sm font-bold">Thông báo</h2>
            <Button
              variant="ghost"
              size="sm"
              disabled={mark.isPending || !count.data}
              onClick={() => mark.mutate(undefined)}
            >
              Đọc tất cả
            </Button>
          </div>
          <NoticeList query={recent} rows={rows} mark={mark} onNavigate={() => setOpen(false)} />
          <Link
            to={`/${user.role.toLowerCase()}/notifications`}
            onClick={() => setOpen(false)}
            className={buttonVariants({ variant: 'ghost', className: 'mt-1 w-full' })}
          >
            Xem toàn bộ thông báo
          </Link>
        </section>
      )}
    </div>
  );
}

export function RecentNotifications() {
  const query = useNotifications('ALL');
  const mark = useMarkRead();
  const rows = query.data?.pages[0]?.items.slice(0, 3) ?? [];
  return <NoticeList query={query} mark={mark} rows={rows} compact />;
}

export function NotificationHistory() {
  const [filter, setFilter] = useState<Filter>('ALL');
  const query = useNotifications(filter);
  const mark = useMarkRead();
  const rows = query.data?.pages.flatMap((page) => page.items) ?? [];
  return (
    <>
      <PageHeader
        title="Thông báo"
        actions={
          <Button
            variant="outline"
            disabled={mark.isPending}
            onClick={() => mark.mutate(undefined)}
          >
            Đánh dấu tất cả đã đọc
          </Button>
        }
      />
      <div className="rounded-2xl border bg-card p-3 sm:p-4">
        <div className="mb-3 flex flex-wrap gap-2" aria-label="Lọc thông báo" role="group">
          {(Object.keys(labels) as Filter[]).map((value) => (
            <Button
              key={value}
              size="sm"
              variant={filter === value ? 'highlight' : 'outline'}
              aria-pressed={filter === value}
              onClick={() => setFilter(value)}
            >
              {labels[value]}
            </Button>
          ))}
        </div>
        <NoticeList query={query} rows={rows} mark={mark} />
        {query.hasNextPage && (
          <Button
            variant="outline"
            disabled={query.isFetchingNextPage}
            onClick={() => void query.fetchNextPage()}
          >
            {query.isFetchingNextPage ? 'Đang tải…' : 'Xem thêm thông báo'}
          </Button>
        )}
      </div>
    </>
  );
}

function NoticeList({
  query,
  rows,
  mark,
  onNavigate,
  compact,
}: {
  query: ReturnType<typeof useNotifications>;
  rows: Notice[];
  mark: ReturnType<typeof useMarkRead>;
  onNavigate?: () => void;
  compact?: boolean;
}) {
  return (
    <>
      {query.isPending && (
        <p role="status" className="p-3 text-sm">
          Đang tải thông báo…
        </p>
      )}
      {query.isError && (
        <div className="p-2 text-sm" role="alert">
          Không thể tải thông báo.{' '}
          <Button variant="ghost" size="sm" onClick={() => void query.refetch()}>
            Thử lại
          </Button>
        </div>
      )}
      {mark.isError && (
        <p role="alert" className="p-2 text-sm text-destructive">
          Không thể cập nhật trạng thái đã đọc.
        </p>
      )}
      {query.isSuccess && !rows.length && (
        <p className="p-3 text-sm text-muted-foreground">Không có thông báo.</p>
      )}
      <ul className={cn('divide-y', onNavigate && 'max-h-[55svh] overflow-y-auto')}>
        {rows.map((notice) => (
          <li key={notice.id} className="flex items-center gap-1 py-1">
            {notice.destination ? (
              <Link
                to={notice.destination}
                onClick={() => {
                  if (!notice.readAt) mark.mutate(notice.id);
                  onNavigate?.();
                }}
                className="min-w-0 flex-1 rounded-xl p-2 text-sm outline-none hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring"
              >
                <NoticeText notice={notice} />
              </Link>
            ) : (
              <div className="min-w-0 flex-1 p-2 text-sm">
                <NoticeText notice={notice} />
                <p className="text-xs text-muted-foreground">Chi tiết không còn khả dụng.</p>
              </div>
            )}
            {!notice.readAt && (!compact || !notice.destination) && (
              <Button
                variant="ghost"
                size="sm"
                disabled={mark.isPending}
                onClick={() => mark.mutate(notice.id)}
              >
                Đánh dấu đã đọc
              </Button>
            )}
          </li>
        ))}
      </ul>
    </>
  );
}

function NoticeText({ notice }: { notice: Notice }) {
  return (
    <>
      <p className={cn('wrap-anywhere', !notice.readAt && 'font-bold')}>
        {!notice.readAt && (
          <span
            className="mr-2 inline-block size-2 rounded-full bg-primary"
            aria-label="Chưa đọc"
          />
        )}
        {notice.title}
      </p>
      <time dateTime={notice.createdAt} className="text-xs text-muted-foreground">
        {formatDateTime(notice.createdAt)}
      </time>
    </>
  );
}
