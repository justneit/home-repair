import { useQuery } from '@tanstack/react-query';
import { MessageCircle } from 'lucide-react';
import { Link } from 'react-router';
import { buttonVariants } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { chatApi } from './chat-api';

export function UnreadBadge({ count }: { count: number }) {
  if (!count) return null;
  return (
    <span className="absolute -top-0.5 -right-1 min-w-4 rounded-full bg-highlight px-1 text-center text-[10px] leading-4 font-bold text-highlight-foreground">
      {count > 99 ? '99+' : count}
    </span>
  );
}

export function ChatIcon({ inverted = false }: { inverted?: boolean }) {
  const user = useAuth().user;
  const { data } = useQuery({
    queryKey: ['chat', 'unread', user?.id],
    queryFn: chatApi.unread,
    enabled: !!user && user.role !== 'ADMIN',
    refetchInterval: 30000,
  });
  if (!user || user.role === 'ADMIN') return null;
  return (
    <Link
      to={`/${user.role.toLowerCase()}/messages`}
      aria-label={data ? `Tin nhắn, ${data} chưa đọc` : 'Tin nhắn'}
      className={buttonVariants({
        variant: 'ghost',
        size: 'icon',
        className: inverted
          ? 'relative text-primary-foreground hover:bg-primary-hover hover:text-primary-foreground'
          : 'relative',
      })}
    >
      <MessageCircle aria-hidden="true" />
      <UnreadBadge count={data ?? 0} />
    </Link>
  );
}

export function ChatServiceLink({
  requestId,
  quotationId,
  bookingId,
}: {
  requestId: number;
  quotationId?: number;
  bookingId?: number;
}) {
  const user = useAuth().user;
  const { data } = useQuery({
    queryKey: ['chat', 'request', user?.id, requestId],
    queryFn: () => chatApi.forRequest(requestId),
    enabled: !!user,
    refetchInterval: 30000,
  });
  const conversation = data?.find((item) =>
    quotationId !== undefined ? item.quotationId === quotationId : item.bookingId === bookingId,
  );
  if (!conversation || !user) return null;
  return (
    <Link
      to={`/${user.role.toLowerCase()}/messages?conversation=${conversation.id}`}
      className={buttonVariants({ variant: 'outline', size: 'sm' })}
    >
      <MessageCircle aria-hidden="true" />
      {conversation.state === 'READ_ONLY' ? 'Xem tin nhắn' : 'Nhắn tin'}
    </Link>
  );
}
