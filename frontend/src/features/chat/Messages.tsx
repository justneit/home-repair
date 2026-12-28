import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Check, CheckCheck, ImagePlus, Send } from 'lucide-react';
import { isAxiosError } from 'axios';
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router';
import { BlobImage } from '@/components/BlobImage';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button, buttonVariants } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Textarea } from '@/components/ui/textarea';
import { authStore } from '@/features/auth/session/auth-store';
import { BOOKING_STATUS_LABEL } from '@/features/bookings/lib/labels';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { useRealtime } from '@/features/realtime/realtime-context';
import { formatCalendarDate, formatDateTime } from '@/features/service-requests/lib/labels';
import { cn } from '@/lib/utils';
import { chatApi, type Conversation, type Draft, type Message } from './chat-api';

const reasons: Record<string, string> = {
  WITHDRAWN: 'Thợ đã rút báo giá.',
  REJECTED: 'Báo giá đã bị từ chối.',
  EXPIRED: 'Báo giá đã hết hạn.',
  REQUEST_EXPIRED: 'Yêu cầu tìm thợ đã hết hạn.',
  CUSTOMER_REJECTED: 'Khách hàng đã từ chối báo giá.',
  ANOTHER_ACCEPTED: 'Khách hàng đã chọn thợ khác.',
  REQUEST_CANCELLED: 'Yêu cầu dịch vụ đã bị hủy.',
  CANCELLED: 'Lịch dịch vụ đã bị hủy.',
  BOOKING_CANCELLED: 'Lịch dịch vụ đã bị hủy.',
  WORKER_CANCELLED: 'Thợ đã hủy lịch dịch vụ.',
  TERMINATED: 'Dịch vụ đã dừng.',
  DISPUTED: 'Dịch vụ đang được xử lý qua quy trình tranh chấp.',
  COMPLETED: 'Thời gian nhắn tin sau khi hoàn thành dịch vụ đã hết.',
};

function durationLabel(seconds: number) {
  const unit =
    seconds >= 172800
      ? (['ngày', 86400] as const)
      : seconds >= 3600
        ? (['giờ', 3600] as const)
        : seconds >= 60
          ? (['phút', 60] as const)
          : (['giây', 1] as const);
  const label = Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 }).format(seconds / unit[1]);
  return `${label} ${unit[0]}`;
}

export function Messages() {
  const [params, setParams] = useSearchParams();
  const requested = Number(params.get('conversation'));
  const selected = Number.isSafeInteger(requested) && requested > 0 ? requested : 0;
  const user = useAuth().user;
  const [search, setSearch] = useState('');
  const root = `/${user?.role.toLowerCase()}/messages`;
  const { data: retention } = useQuery({
    queryKey: ['chat-retention'],
    queryFn: chatApi.retention,
    staleTime: 300000,
  });
  const list = useInfiniteQuery({
    queryKey: ['chat', 'list', user?.id, search],
    initialPageParam: 0,
    queryFn: ({ pageParam }) => chatApi.list(search, pageParam),
    getNextPageParam: (last) => last.next ?? undefined,
    refetchInterval: 30000,
  });
  const conversations = Array.from(
    new Map(list.data?.pages.flatMap((page) => page.items.map((c) => [c.id, c] as const))).values(),
  );
  return (
    <div className="min-w-0 space-y-6">
      <PageHeader title="Tin nhắn" description="Trao đổi riêng về báo giá và lịch dịch vụ." />
      <div className="grid min-h-[32rem] rounded-2xl border bg-card md:grid-cols-[minmax(14rem,1fr)_minmax(0,2fr)]">
        <aside className={cn('min-w-0 p-3 md:border-r', selected > 0 && 'hidden md:block')}>
          <Input
            aria-label="Tìm cuộc trò chuyện"
            placeholder="Tìm theo tên hoặc dịch vụ"
            maxLength={120}
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
          {list.isPending && (
            <p className="p-3 text-sm" role="status">
              Đang tải cuộc trò chuyện…
            </p>
          )}
          {list.isError && (
            <Button variant="ghost" onClick={() => void list.refetch()}>
              Tải lại danh sách
            </Button>
          )}
          {list.isSuccess && !conversations.length && (
            <p className="p-3 text-sm text-muted-foreground">
              {search
                ? 'Không tìm thấy cuộc trò chuyện.'
                : 'Cuộc trò chuyện xuất hiện khi thợ gửi báo giá.'}
            </p>
          )}
          <ul className="mt-2 grid max-h-[60svh] gap-1 overflow-auto">
            {conversations.map((item) => (
              <li key={item.id}>
                <Link
                  to={`${root}?conversation=${item.id}`}
                  aria-current={selected === item.id ? 'page' : undefined}
                  className={cn(
                    'flex items-start justify-between gap-2 rounded-xl p-3 outline-none focus-visible:ring-[3px] focus-visible:ring-ring',
                    selected === item.id
                      ? 'bg-highlight text-highlight-foreground'
                      : 'hover:bg-accent',
                  )}
                >
                  <span className="min-w-0">
                    <span className="block truncate font-semibold">{item.participantName}</span>
                    <span className="block truncate text-sm">{item.title}</span>
                    {item.state === 'READ_ONLY' && <span className="text-xs">Đã đóng</span>}
                  </span>
                  {item.unread > 0 && (
                    <Badge variant="default" aria-label={`${item.unread} tin chưa đọc`}>
                      {item.unread}
                    </Badge>
                  )}
                </Link>
              </li>
            ))}
          </ul>
          {list.hasNextPage && (
            <Button
              variant="ghost"
              disabled={list.isFetchingNextPage}
              onClick={() => void list.fetchNextPage()}
            >
              Xem thêm cuộc trò chuyện
            </Button>
          )}
        </aside>
        {selected > 0 && user ? (
          <ConversationPanel
            key={selected}
            id={selected}
            userId={user.id}
            goBack={() => setParams({})}
          />
        ) : (
          <p className="hidden self-center p-8 text-center text-sm text-muted-foreground md:block">
            Chọn một cuộc trò chuyện để xem tin nhắn.
          </p>
        )}
      </div>
      <p className="text-sm text-muted-foreground">
        {retention && Number.isFinite(retention.historySeconds)
          ? `Bạn có thể nhắn thêm ${durationLabel(retention.graceSeconds)} sau khi hoàn thành dịch vụ. Sau khi cuộc trò chuyện đóng, bạn có ${durationLabel(retention.historySeconds)} để xem lịch sử. Homivo xóa nội dung sau ${durationLabel(retention.purgeSeconds)}, trừ khi đang xử lý tranh chấp.`
          : 'Lịch sử có thời hạn truy cập sau khi cuộc trò chuyện đóng. Nội dung có thể được giữ lâu hơn để xử lý tranh chấp.'}
      </p>
    </div>
  );
}

function ConversationPanel({
  id,
  userId,
  goBack,
}: {
  id: number;
  userId: number;
  goBack: () => void;
}) {
  const queryClient = useQueryClient();
  const { connected } = useRealtime();
  const log = useRef<HTMLDivElement>(null);
  const lastSeen = useRef(0);
  const scrollHeight = useRef<number | null>(null);
  const current = useInfiniteQuery({
    queryKey: ['chat', 'history', userId, id],
    initialPageParam: 0,
    queryFn: ({ pageParam }) => chatApi.history(id, pageParam),
    getNextPageParam: (page) => page.messages.next ?? undefined,
    refetchInterval: 15000,
    retry: (attempt, error) =>
      !(isAxiosError(error) && error.response?.status === 404) && attempt < 2,
  });
  const [now, setNow] = useState(Date.now);
  const first = current.data?.pages[0];
  const conversation = first?.conversation;
  const latest = first?.messages.items[0]?.id ?? 0;
  const historyUntil = conversation?.historyUntil;
  const closesAt = conversation?.closesAt;
  const elapsed = (date: string | null | undefined) => !!date && now >= Date.parse(date);
  const archived =
    elapsed(historyUntil) ||
    (isAxiosError(current.error) && current.error.response?.status === 404);
  const closed = conversation?.state === 'READ_ONLY' || elapsed(closesAt);
  const messages = Array.from(
    new Map(
      current.data?.pages.flatMap((page) =>
        page.messages.items.map((message) => [message.id, message] as const),
      ),
    ).values(),
  ).sort((a, b) => a.id - b.id);
  const pageCount = current.data?.pages.length;

  function loadOlder() {
    scrollHeight.current = log.current?.scrollHeight ?? null;
    void current.fetchNextPage().then((result) => {
      if (result.isFetchNextPageError) scrollHeight.current = null;
    });
  }

  useEffect(() => {
    function tick() {
      setNow(Date.now());
    }
    const timer = setInterval(tick, 1000);
    document.addEventListener('visibilitychange', tick);
    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', tick);
    };
  }, []);

  useEffect(() => {
    if (archived || !latest || latest <= lastSeen.current) return;
    const mark = () => {
      if (document.visibilityState !== 'visible' || latest <= lastSeen.current) return;
      lastSeen.current = latest;
      void chatApi
        .read(id, latest)
        .then(() => queryClient.invalidateQueries({ queryKey: ['chat'] }))
        .catch(() => {
          lastSeen.current = 0;
        });
    };
    mark();
    document.addEventListener('visibilitychange', mark);
    return () => document.removeEventListener('visibilitychange', mark);
  }, [archived, current.dataUpdatedAt, id, latest, queryClient]);

  useEffect(() => {
    if (!log.current) return;
    if (scrollHeight.current !== null) {
      log.current.scrollTop += log.current.scrollHeight - scrollHeight.current;
      scrollHeight.current = null;
    } else {
      log.current.scrollTop = log.current.scrollHeight;
    }
  }, [latest, pageCount, archived]);

  return (
    <section className="flex min-w-0 flex-col" aria-label="Nội dung cuộc trò chuyện">
      <div className="flex flex-wrap items-start gap-2 border-b p-3 sm:p-4">
        <Button
          variant="ghost"
          size="icon"
          onClick={goBack}
          aria-label="Về danh sách tin nhắn"
          className="md:hidden"
        >
          <ArrowLeft />
        </Button>
        {conversation && !archived ? (
          <>
            <div className="min-w-0 flex-[1_1_12rem]">
              <h2 className="font-bold wrap-anywhere">{conversation.participantName}</h2>
              <p className="text-sm wrap-anywhere text-muted-foreground">{conversation.title}</p>
              {conversation.bookingStatus && (
                <p className="mt-1 text-xs text-muted-foreground">
                  {BOOKING_STATUS_LABEL[conversation.bookingStatus]}
                  {conversation.appointmentDate &&
                    conversation.appointmentTime &&
                    ` · ${conversation.appointmentTime.slice(0, 5)}, ${formatCalendarDate(conversation.appointmentDate)}`}
                </p>
              )}
            </div>
            <Link
              to={conversation.serviceDestination}
              className={buttonVariants({ variant: 'outline', size: 'sm', className: 'shrink-0' })}
            >
              {conversation.bookingId ? 'Xem lịch dịch vụ' : 'Xem chi tiết dịch vụ'}
            </Link>
          </>
        ) : (
          <h2 className="font-bold">Cuộc trò chuyện</h2>
        )}
      </div>
      {archived ? (
        <p className="p-4 text-sm text-muted-foreground">
          Cuộc trò chuyện đã hết thời hạn xem hoặc không còn khả dụng.
        </p>
      ) : current.isPending ? (
        <p className="p-4 text-sm" role="status">
          Đang tải tin nhắn…
        </p>
      ) : (current.isError && !current.isFetchNextPageError) || !conversation ? (
        <Alert className="m-3 w-auto">
          <p>Không thể tải tin nhắn.</p>
          <Button variant="outline" onClick={() => void current.refetch()}>
            Thử lại
          </Button>
        </Alert>
      ) : (
        <>
          {!connected && (
            <p className="border-b px-4 py-2 text-xs text-muted-foreground" role="status">
              Mất kết nối trực tiếp. Đang đồng bộ lại…
            </p>
          )}
          {conversation.state === 'GRACE' && !closed && closesAt && (
            <p className="border-b px-4 py-2 text-sm">
              Bạn có thể gửi tin đến {formatDateTime(closesAt)}.
            </p>
          )}
          <div
            ref={log}
            role="log"
            aria-label="Lịch sử tin nhắn"
            className="flex max-h-[55svh] min-h-36 flex-1 flex-col gap-3 overflow-auto p-3 sm:p-4"
          >
            {current.hasNextPage && (
              <Button
                variant="outline"
                className="self-center"
                size="sm"
                disabled={current.isFetching}
                onClick={loadOlder}
              >
                {current.isFetchingNextPage ? 'Đang tải…' : 'Tải tin nhắn cũ hơn'}
              </Button>
            )}
            {current.isFetchNextPageError && (
              <p role="alert" className="text-sm text-destructive">
                Không thể tải tin nhắn cũ.
              </p>
            )}
            {!messages.length && (
              <p className="self-center text-sm text-muted-foreground">Chưa có tin nhắn.</p>
            )}
            {messages.map((message) => (
              <MessageBubble
                key={message.id}
                message={message}
                conversation={conversation}
                mine={message.senderId === userId}
              />
            ))}
          </div>
          {closed ? (
            <div className="border-t p-4 text-sm" role="status">
              <p className="font-semibold">Cuộc trò chuyện chỉ có thể xem</p>
              <p>{reasons[conversation.reason ?? ''] ?? 'Cuộc trò chuyện đã đóng.'}</p>
              {historyUntil && <p>Bạn có thể xem lịch sử đến {formatDateTime(historyUntil)}.</p>}
            </div>
          ) : (
            <Composer
              key={conversation.quotationId}
              id={id}
              quotationId={conversation.quotationId}
              userId={userId}
            />
          )}
        </>
      )}
    </section>
  );
}

function MessageBubble({
  message,
  conversation,
  mine,
}: {
  message: Message;
  conversation: Conversation;
  mine: boolean;
}) {
  const image = useQuery({
    queryKey: ['chat', 'image', conversation.id, message.id],
    queryFn: ({ signal }) => chatApi.image(conversation.id, message.id, signal),
    enabled: message.image,
    gcTime: 0,
    staleTime: Infinity,
    retry: false,
  });
  const seen = message.id <= conversation.peerReadId;
  return (
    <div
      className={cn(
        'max-w-[92%] rounded-2xl px-3 py-2 text-sm sm:max-w-[80%]',
        mine ? 'self-end bg-primary text-primary-foreground' : 'self-start border bg-secondary',
      )}
    >
      {message.image &&
        (image.data ? (
          <BlobImage
            blob={image.data}
            alt="Ảnh đính kèm trong tin nhắn"
            className="mb-1 max-h-64 rounded-xl object-contain"
          />
        ) : (
          <p>{image.isError ? 'Ảnh không còn khả dụng.' : 'Đang tải ảnh…'}</p>
        ))}
      {message.body && <p className="wrap-anywhere whitespace-pre-wrap">{message.body}</p>}
      <p className="mt-1 flex items-center justify-end gap-1 text-xs">
        <time dateTime={message.createdAt}>{formatDateTime(message.createdAt)}</time>
        {mine &&
          (seen ? (
            <CheckCheck className="size-4" aria-label="Đã xem" />
          ) : (
            <Check className="size-4" aria-label="Đã gửi" />
          ))}
      </p>
    </div>
  );
}

function Composer({
  id,
  quotationId,
  userId,
}: {
  id: number;
  quotationId: number;
  userId: number;
}) {
  const { sendText } = useRealtime();
  const queries = useQueryClient();
  const fileInput = useRef<HTMLInputElement>(null);
  const [body, setBody] = useState('');
  const [image, setImage] = useState<File>();
  const [error, setError] = useState('');
  const [draft, setDraft] = useState<Draft>();
  const send = useMutation({
    mutationFn: async (value: Draft) => {
      if (
        !value.image &&
        (await sendText({
          conversationId: id,
          quotationId,
          clientId: value.clientId,
          body: value.body,
        }))
      )
        return;
      if (authStore.getState().user?.id !== userId) throw new Error('Phiên đã thay đổi.');
      await chatApi.send(id, quotationId, value);
    },
    onSuccess: () => {
      setDraft(undefined);
      setBody('');
      setImage(undefined);
      if (fileInput.current) fileInput.current.value = '';
      void queries.invalidateQueries({ queryKey: ['chat'] });
    },
    onError: (failure) => {
      const status = isAxiosError(failure) ? failure.response?.status : undefined;
      setError(
        status === 429
          ? 'Bạn gửi quá nhanh. Vui lòng thử lại sau.'
          : status === 409 || status === 404
            ? 'Cuộc trò chuyện đã đóng.'
            : status === 400 || status === 413
              ? 'Tin nhắn hoặc ảnh không hợp lệ.'
              : 'Chưa thể xác nhận đã gửi. Vui lòng thử lại.',
      );
      if (status === 404 || status === 409) void queries.invalidateQueries({ queryKey: ['chat'] });
    },
  });
  function submit(event: FormEvent) {
    event.preventDefault();
    if ((!body.trim() && !image) || send.isPending) return;
    const outgoing = draft ?? { clientId: crypto.randomUUID(), body, image };
    setDraft(outgoing);
    setError('');
    send.mutate(outgoing);
  }
  return (
    <form onSubmit={submit} className="grid gap-2 border-t p-3">
      {error && (
        <p className="text-sm text-destructive" role="alert">
          {error}
        </p>
      )}
      {image && (
        <div className="flex items-center gap-2 text-sm">
          <span className="min-w-0 flex-1 truncate">{image.name}</span>
          <Button
            type="button"
            variant="ghost"
            size="sm"
            disabled={send.isPending}
            onClick={() => {
              setImage(undefined);
              setDraft(undefined);
              if (fileInput.current) fileInput.current.value = '';
            }}
          >
            Bỏ ảnh
          </Button>
        </div>
      )}
      <div className="flex items-end gap-2">
        <input
          hidden
          ref={fileInput}
          type="file"
          accept="image/jpeg,image/png,image/webp"
          onChange={(event) => {
            const file = event.target.files?.[0];
            if (!file) return;
            if (
              file.size > 5 * 1024 * 1024 ||
              !['image/jpeg', 'image/png', 'image/webp'].includes(file.type)
            ) {
              setError('Chọn ảnh JPEG, PNG hoặc WebP, tối đa 5 MB.');
              event.target.value = '';
              return;
            }
            setImage(file);
            setDraft(undefined);
            setError('');
          }}
        />
        <Button
          type="button"
          variant="outline"
          size="icon"
          aria-label="Đính kèm ảnh"
          disabled={send.isPending}
          onClick={() => fileInput.current?.click()}
        >
          <ImagePlus />
        </Button>
        <Textarea
          rows={1}
          className="min-h-10 resize-y"
          aria-label="Nội dung tin nhắn"
          placeholder="Viết tin nhắn…"
          value={body}
          maxLength={2000}
          disabled={send.isPending}
          onChange={(event) => {
            setBody(event.target.value);
            setDraft(undefined);
          }}
        />
        <Button
          type="submit"
          variant="highlight"
          aria-label={send.isPending ? 'Đang gửi' : 'Gửi tin nhắn'}
          disabled={send.isPending || (!body.trim() && !image)}
        >
          <Send />
        </Button>
      </div>
    </form>
  );
}
