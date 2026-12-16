import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { BlobImage } from '@/components/BlobImage';
import { PageHeader } from '@/components/PageHeader';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import type { CursorPage, Message } from '@/features/chat/chat-api';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { apiClient } from '@/services/api-client';

type Dispute = { bookingId: number; title: string; openedAt: string };
type Evidence = {
  title: string;
  customerName: string;
  workerName: string;
  messages: CursorPage<Message>;
};
const base = '/v1/admin/chat/disputes';
const route = '/admin/chat-disputes';

export function AdminChatDisputesPage() {
  const list = useInfiniteQuery({
    queryKey: ['chat', 'admin-disputes'],
    initialPageParam: 0,
    queryFn: ({ pageParam }) =>
      apiClient
        .get<CursorPage<Dispute>>(base, {
          params: { before: pageParam },
        })
        .then(({ data }) => data),
    getNextPageParam: (page) => page.next ?? undefined,
    refetchInterval: 30000,
  });
  const rows = list.data?.pages.flatMap((page) => page.items) ?? [];
  return (
    <>
      <PageHeader
        title="Tranh chấp dịch vụ"
        description="Tra cứu tin nhắn phục vụ xử lý tranh chấp."
      />
      <div className="grid gap-2 rounded-2xl border bg-card p-4">
        {list.isPending && <p role="status">Đang tải tranh chấp…</p>}
        {list.isError && <p role="alert">Không thể tải danh sách tranh chấp.</p>}
        {list.isSuccess && rows.length === 0 && <p>Không có tranh chấp đang mở.</p>}
        <ul className="divide-y">
          {rows.map((item) => (
            <li key={item.bookingId}>
              <Link
                to={`${route}/${item.bookingId}`}
                className="grid gap-1 rounded-xl p-3 outline-none hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring"
              >
                <span className="font-semibold">{item.title}</span>
                <time className="text-sm text-muted-foreground" dateTime={item.openedAt}>
                  {formatDateTime(item.openedAt)}
                </time>
              </Link>
            </li>
          ))}
        </ul>
        {list.hasNextPage && (
          <Button
            variant="outline"
            disabled={list.isFetchingNextPage}
            onClick={() => void list.fetchNextPage()}
          >
            Xem thêm tranh chấp
          </Button>
        )}
      </div>
    </>
  );
}

export function AdminChatDisputeDetailPage() {
  return <DisputeEvidence key={useParams().id} />;
}

function DisputeEvidence() {
  const id = Number(useParams().id);
  const navigate = useNavigate();
  const queries = useQueryClient();
  const [note, setNote] = useState('');
  const [opened, setOpened] = useState(false);
  const path = `${base}/${id}`;
  const evidence = useInfiniteQuery({
    queryKey: ['admin-chat-evidence', id],
    initialPageParam: 0,
    queryFn: ({ pageParam }) =>
      apiClient
        .get<Evidence>(`${path}/messages`, {
          params: { before: pageParam },
        })
        .then(({ data }) => data),
    getNextPageParam: (page) => page.messages.next ?? undefined,
    enabled: opened && Number.isSafeInteger(id) && id > 0,
    retry: false,
    gcTime: 0,
    refetchOnWindowFocus: false,
  });
  const resolution = useMutation({
    mutationFn: () => apiClient.put(`${path}/resolution`, { note }),
    onSuccess: async () => {
      await queries.invalidateQueries({ queryKey: ['chat', 'admin-disputes'] });
      void navigate(route);
    },
  });
  const record = evidence.data?.pages[0];
  function submit(event: FormEvent) {
    event.preventDefault();
    if (note.trim() && !resolution.isPending) resolution.mutate();
  }
  return (
    <>
      <PageHeader
        title={record?.title ?? 'Hồ sơ tranh chấp'}
        actions={
          <Link
            to={route}
            className="rounded-lg px-2 py-1 text-sm text-primary underline focus-visible:ring-[3px] focus-visible:ring-ring"
          >
            Danh sách tranh chấp
          </Link>
        }
      />
      {!opened && <Button onClick={() => setOpened(true)}>Mở lịch sử tin nhắn</Button>}
      {opened && evidence.isPending && <p role="status">Đang tải hồ sơ tranh chấp…</p>}
      {evidence.isError && (
        <p role="alert">Hồ sơ không còn khả dụng hoặc bạn không có quyền truy cập.</p>
      )}
      {record && !evidence.isError && (
        <div className="grid gap-4 rounded-2xl border bg-card p-4">
          <p className="font-semibold">
            {record.customerName} · {record.workerName}
          </p>
          <p className="text-sm text-muted-foreground">
            Homivo ghi lại lượt xem tin nhắn và ảnh trong hồ sơ tranh chấp.
          </p>
          <ul className="grid max-h-[52svh] gap-2 overflow-auto">
            {evidence.data?.pages
              .flatMap((page) => page.messages.items)
              .map((message) => (
                <li key={message.id} className="rounded-xl border p-3">
                  <time className="text-xs text-muted-foreground" dateTime={message.createdAt}>
                    {formatDateTime(message.createdAt)}
                  </time>
                  {message.body && (
                    <p className="wrap-anywhere whitespace-pre-wrap">{message.body}</p>
                  )}
                  {message.image && <EvidenceImage path={path} message={message.id} />}
                </li>
              ))}
          </ul>
          {evidence.hasNextPage && (
            <Button
              variant="outline"
              disabled={evidence.isFetchingNextPage}
              onClick={() => void evidence.fetchNextPage()}
            >
              Tải tin nhắn cũ hơn
            </Button>
          )}
          <form onSubmit={submit} className="grid gap-2 border-t pt-4">
            <Label htmlFor="dispute-resolution">Kết quả xử lý tranh chấp</Label>
            <Textarea
              id="dispute-resolution"
              required
              maxLength={500}
              value={note}
              onChange={(event) => setNote(event.target.value)}
            />
            <p className="text-sm text-muted-foreground">
              Khi ghi nhận kết quả, lịch xóa tin nhắn được tiếp tục theo ngày đóng cuộc trò chuyện.
            </p>
            {resolution.isError && (
              <p role="alert" className="text-sm text-destructive">
                Không thể lưu kết quả xử lý.
              </p>
            )}
            <Button
              variant="highlight"
              type="submit"
              className="justify-self-start"
              disabled={resolution.isPending || !note.trim()}
            >
              {resolution.isPending ? 'Đang lưu…' : 'Ghi nhận đã xử lý'}
            </Button>
          </form>
        </div>
      )}
    </>
  );
}

function EvidenceImage({ path, message }: { path: string; message: number }) {
  const [opened, setOpened] = useState(false);
  const image = useQuery({
    queryKey: ['admin-chat-evidence', path, message],
    queryFn: ({ signal }) =>
      apiClient
        .get<Blob>(`${path}/messages/${message}/image`, {
          responseType: 'blob',
          signal,
        })
        .then(({ data }) => data),
    enabled: opened,
    retry: false,
    gcTime: 0,
    refetchOnWindowFocus: false,
  });
  if (!opened)
    return (
      <Button size="sm" variant="outline" onClick={() => setOpened(true)}>
        Xem ảnh
      </Button>
    );
  if (!image.data)
    return <p className="text-sm">{image.isError ? 'Ảnh không còn khả dụng.' : 'Đang tải ảnh…'}</p>;
  return (
    <BlobImage
      blob={image.data}
      alt="Ảnh đính kèm trong hồ sơ tranh chấp"
      className="max-h-80 rounded-xl object-contain"
    />
  );
}
