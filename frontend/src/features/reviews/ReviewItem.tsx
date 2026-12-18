import { BadgeCheck, Star } from 'lucide-react';
import { useState, useRef } from 'react';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Textarea } from '@/components/ui/textarea';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { BlobImage } from '@/components/BlobImage';
import { useQuery } from '@tanstack/react-query';
import { apiClient } from '@/services/api-client';
import { labels, message, useReviewAction, type Review, type Scope, type Target } from './api';
import { ReviewForm } from './ReviewForm';

const actions: Record<string, string> = {
  CREATE: 'Đăng',
  EDIT: 'Sửa',
  REPORT: 'Báo cáo',
  REPLY: 'Trả lời',
  EDIT_REPLY: 'Sửa',
  DELETE: 'Xóa',
  HIDE: 'Ẩn',
  RESTORE: 'Khôi phục',
  DISMISS: 'Giữ nguyên',
};
const targets = { REVIEW: 'đánh giá', RESPONSE: 'phản hồi' };
function ContentActions({ item, target, scope }: { item: Review; target: Target; scope: Scope }) {
  const { user } = useAuth();
  const [operation, setOperation] = useState('');
  const action = useReviewAction();
  const admin = scope === 'admin';
  const response = target === 'RESPONSE';
  const hidden = response ? item.responseHidden : item.hidden;
  const role = user?.role.toLowerCase();
  const report =
    (role === 'worker' || role === 'customer') &&
    !admin &&
    !hidden &&
    !item.hidden &&
    !(scope === 'customer' && !response) &&
    !(scope === 'worker' && response);
  const manage = scope === 'worker' && response && !hidden;
  const active = item.history.some((log) => log.open && log.target === target);
  const start = (name: string) => {
    action.reset();
    setOperation(name);
  };
  const reply = operation === 'REPLY' || operation === 'EDIT_REPLY';
  return (
    <div className="grid gap-2">
      <div className="flex flex-wrap gap-2">
        {admin && (
          <>
            {(!response || item.response) && (
              <Button variant="outline" onClick={() => start(hidden ? 'RESTORE' : 'HIDE')}>
                {hidden ? 'Khôi phục' : 'Ẩn'} {targets[target]}
              </Button>
            )}
            {active && (
              <Button variant="secondary" onClick={() => start('DISMISS')}>
                Bác báo cáo {targets[target]}
              </Button>
            )}
          </>
        )}
        {report && (!response || item.response) && (
          <Button variant="ghost" size="sm" onClick={() => start('REPORT')}>
            Báo cáo {targets[target]}
          </Button>
        )}
        {manage && (
          <>
            <Button variant="outline" onClick={() => start(item.response ? 'EDIT_REPLY' : 'REPLY')}>
              {item.response ? 'Sửa phản hồi' : 'Viết phản hồi'}
            </Button>
            {item.response && (
              <Button variant="ghost" onClick={() => start('DELETE')}>
                Xóa phản hồi
              </Button>
            )}
          </>
        )}
      </div>
      {operation && (
        <form
          className="grid gap-3"
          onSubmit={(e) => {
            e.preventDefault();
            const value = String(new FormData(e.currentTarget).get('value') ?? '').trim();
            const { id, revision } = item;
            const url = '/v1/worker/reviews/' + id + '/response';
            const request =
              operation === 'REPORT'
                ? {
                    url: '/v1/' + role + '/reviews/' + id + '/reports',
                    data: { target, reason: value, revision },
                  }
                : admin
                  ? {
                      url: '/v1/admin/reviews/' + id + '/moderation',
                      data: { target, reason: value, revision, decision: operation },
                    }
                  : operation === 'DELETE'
                    ? { url: url + '?revision=' + revision, method: 'delete' as const }
                    : {
                        url,
                        method: item.response ? ('put' as const) : ('post' as const),
                        data: { text: value, revision },
                      };
            action.mutate(request, { onSuccess: () => setOperation('') });
          }}
        >
          {operation === 'DELETE' ? (
            <p>Xóa phản hồi công khai này?</p>
          ) : (
            <label className="grid gap-2 text-sm font-semibold">
              {reply ? 'Phản hồi công khai · Không chia sẻ thông tin riêng tư' : 'Lý do bắt buộc'}
              <Textarea
                name="value"
                key={operation}
                required
                maxLength={reply ? 1000 : 500}
                defaultValue={reply ? (item.response ?? '') : ''}
              />
            </label>
          )}
          <div className="flex flex-wrap gap-2">
            <Button type="submit" disabled={action.isPending}>
              {operation === 'REPORT' ? 'Gửi báo cáo' : reply ? 'Đăng phản hồi' : 'Xác nhận'}
            </Button>
            <Button variant="outline" type="button" onClick={() => start('')}>
              Hủy
            </Button>
          </div>
        </form>
      )}
      {action.error && (
        <p role="alert" className="text-destructive-strong">
          {message(action.error)}
        </p>
      )}
      {action.isSuccess && (
        <p role="status" className="text-success-strong">
          Đã ghi nhận.
        </p>
      )}
    </div>
  );
}

export function ReviewItem({ item, scope }: { item: Review; scope: Scope }) {
  const [editing, setEditing] = useState(false);
  const [saved, setSaved] = useState(false);
  const admin = scope === 'admin';
  return (
    <Card>
      <CardContent className="grid gap-3 px-4 text-sm wrap-anywhere sm:px-6">
        <div className="flex flex-wrap items-center gap-2">
          <strong>{item.author}</strong>
          <Badge variant="success">
            <BadgeCheck className="size-4" aria-hidden />
            Lịch dịch vụ đã xác thực
          </Badge>
          <time className="text-muted-foreground" dateTime={item.created}>
            {new Date(item.created).toLocaleDateString('vi-VN')}
          </time>
          {item.hidden && <Badge variant="warning">Đánh giá đã ẩn</Badge>}
        </div>
        {(admin || scope === 'customer') && (
          <p className="font-semibold">
            Thợ {item.workerName}
            {admin && ' · #' + item.workerId}
          </p>
        )}
        <div
          className="flex gap-1 text-warning-strong"
          role="img"
          aria-label={item.rating + ' sao'}
        >
          {[1, 2, 3, 4, 5].map((n) => (
            <Star
              key={n}
              className={'size-5 ' + (n <= item.rating ? 'fill-current' : 'text-muted-foreground')}
              aria-hidden
            />
          ))}
        </div>
        {item.feedback && <p className="whitespace-pre-line">{item.feedback}</p>}
        {!!item.tags.length && (
          <div className="flex flex-wrap gap-2">
            {item.tags.map((tag) => (
              <Badge key={tag} variant="muted">
                {labels[tag]}
              </Badge>
            ))}
          </div>
        )}
        {(admin || !item.hidden) && !!item.photos.length && (
          <div className="grid grid-cols-2 gap-2 md:grid-cols-4">
            {item.photos.map((photo, i) => (
              <ReviewPhoto
                key={photo}
                admin={admin}
                worker={item.workerId}
                photo={photo}
                index={i}
              />
            ))}
          </div>
        )}
        {item.editable &&
          item.booking &&
          (editing ? (
            <ReviewForm
              review={item}
              booking={item.booking}
              done={() => {
                setEditing(false);
                setSaved(true);
              }}
              close={() => setEditing(false)}
            />
          ) : (
            <Button
              className="justify-self-start"
              variant="outline"
              onClick={() => {
                setSaved(false);
                setEditing(true);
              }}
            >
              Sửa đánh giá
            </Button>
          ))}
        {saved && <p role="status">Đã lưu thay đổi.</p>}
        <ContentActions item={item} scope={scope} target="REVIEW" />
        {(item.response || scope === 'worker' || admin) && (
          <div className="grid gap-2 rounded-xl bg-secondary p-4">
            <strong>Phản hồi của thợ {item.responseHidden && ' · Đã ẩn'}</strong>
            {item.response && <p className="whitespace-pre-line">{item.response}</p>}
            <ContentActions item={item} scope={scope} target="RESPONSE" />
          </div>
        )}
        {admin && (
          <details open={item.history.some((log) => log.open)}>
            <summary className="cursor-pointer font-semibold">
              Báo cáo và lịch sử ({item.history.length})
            </summary>
            <ol className="divide-y">
              {item.history.map((log, i) => (
                <li key={i} className="grid gap-1 py-3">
                  <span>
                    {actions[log.action]} {targets[log.target]} · #{log.actor} ·{' '}
                    {new Date(log.at).toLocaleString('vi-VN')}
                  </span>
                  {log.open && <Badge variant="warning">Chờ xử lý</Badge>}
                  {log.reason}
                  {log.content && <p className="text-muted-foreground">{log.content}</p>}
                </li>
              ))}
            </ol>
          </details>
        )}
      </CardContent>
    </Card>
  );
}

function ReviewPhoto({
  worker,
  photo,
  index,
  admin,
}: {
  worker: number;
  photo: number;
  index: number;
  admin: boolean;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const alt = 'Ảnh công việc ' + (index + 1);
  const url = admin
    ? '/v1/admin/reviews/' + worker + '/photos/' + photo
    : '/v1/workers/' + worker + '/reviews/photos/' + photo;
  const query = useQuery({
    queryKey: ['reviews', 'photo', url],
    queryFn: async () => (await apiClient.get<Blob>(url, { responseType: 'blob' })).data,
    retry: false,
  });
  if (query.isError)
    return (
      <Button variant="outline" onClick={() => query.refetch()}>
        Tải lại ảnh
      </Button>
    );
  if (query.isPending) return <span role="status">Đang tải ảnh…</span>;
  return (
    <>
      <button
        className="cursor-zoom-in overflow-hidden rounded-xl border"
        aria-label={'Phóng to ảnh ' + (index + 1)}
        onClick={() => dialog.current?.showModal()}
      >
        <BlobImage blob={query.data} alt={alt} className="aspect-[4/3] size-full object-cover" />
      </button>
      <dialog
        ref={dialog}
        aria-label={alt}
        className="m-auto max-w-[92vw] rounded-2xl bg-card p-3 text-foreground backdrop:bg-primary/70"
      >
        <BlobImage blob={query.data} alt={alt} className="max-h-[75vh] object-contain" />
        <Button className="mt-3" onClick={() => dialog.current?.close()}>
          Đóng ảnh
        </Button>
      </dialog>
    </>
  );
}
