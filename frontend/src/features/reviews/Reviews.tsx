import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { bookingPath, read, type Review, type Page, type Scope } from './api';
import { ReviewForm } from './ReviewForm';
import { ReviewItem } from './ReviewItem';
import { Pager, Reputation } from './Reputation';

export function BookingReview({ booking }: { booking: number }) {
  const [sent, setSent] = useState(false);
  const query = useQuery({
    queryKey: ['reviews', 'booking', booking],
    queryFn: () => read<{ eligible: boolean; review: Review | null }>(bookingPath(booking)),
  });
  if (query.isPending) return <AccountLoading>Đang tải đánh giá…</AccountLoading>;
  if (query.isError) return <AccountFeedback error={query.error} retry={() => query.refetch()} />;
  return (
    <section className="grid gap-3">
      {sent && (
        <p role="status" className="font-semibold text-success-strong">
          Cảm ơn bạn đã đánh giá dịch vụ.
        </p>
      )}
      {query.data.review ? (
        <ReviewItem item={query.data.review} scope="customer" />
      ) : (
        <Card>
          <CardContent className="grid gap-4">
            <h2 className="text-xl font-bold">Đánh giá thợ</h2>
            {query.data.eligible ? (
              <ReviewForm booking={booking} done={() => setSent(true)} />
            ) : (
              <p>
                Chưa thể đánh giá hoặc đã quá hạn 30 ngày. Lịch có tranh chấp cần được giải quyết
                trước.
              </p>
            )}
          </CardContent>
        </Card>
      )}
    </section>
  );
}

export function Reviews({ scope, profile }: { scope: Scope; profile?: string }) {
  const [page, setPage] = useState(0);
  const [filters, setFilters] = useState<Record<string, string>>({});
  const update = (field: string, value: string) => {
    setPage(0);
    setFilters({ ...filters, [field]: value });
  };
  const url =
    scope === 'public' ? '/v1/workers/' + profile + '/reviews' : '/v1/' + scope + '/reviews';
  const query = useQuery({
    queryKey: ['reviews', url, filters, page],
    queryFn: () => read<Page>(url, { ...filters, page }),
    retry: false,
  });
  const admin = scope === 'admin';
  return (
    <section id="reviews" className="grid min-w-0 gap-4">
      {query.data?.summary && <Reputation data={query.data.summary} />}
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
        <NativeSelect
          aria-label="Lọc theo số sao"
          value={filters.rating ?? ''}
          onChange={(e) => update('rating', e.target.value)}
        >
          <option value="">Tất cả số sao</option>
          {[5, 4, 3, 2, 1].map((n) => (
            <option key={n} value={n}>
              {n} sao
            </option>
          ))}
        </NativeSelect>
        <NativeSelect
          aria-label="Sắp xếp"
          value={filters.sort ?? 'NEWEST'}
          onChange={(e) => update('sort', e.target.value)}
        >
          <option value="NEWEST">Mới nhất</option>
          <option value="OLDEST">Cũ nhất</option>
          <option value="HIGHEST">Điểm cao nhất</option>
          <option value="LOWEST">Điểm thấp nhất</option>
        </NativeSelect>
        {(admin || scope === 'worker') && (
          <NativeSelect
            aria-label="Trạng thái"
            value={filters.status ?? 'ALL'}
            onChange={(e) => update('status', e.target.value)}
          >
            <option value="ALL">Mọi trạng thái</option>
            {admin ? (
              <>
                <option value="REPORTED">Có báo cáo chờ xử lý</option>
                <option value="HIDDEN">Có nội dung đã ẩn</option>
                <option value="PUBLISHED">Đang công khai</option>
              </>
            ) : (
              <option value="UNANSWERED">Chưa phản hồi</option>
            )}
          </NativeSelect>
        )}
      </div>
      {admin && (
        <form
          className="grid items-end gap-3 text-sm font-semibold sm:grid-cols-2 lg:grid-cols-5"
          onSubmit={(e) => {
            e.preventDefault();
            const form = new FormData(e.currentTarget);
            setPage(0);
            setFilters({
              ...filters,
              ...Object.fromEntries([...form.entries()].map(([key, v]) => [key, String(v)])),
            });
          }}
        >
          <label>
            Tìm nội dung
            <Input name="q" placeholder="Nhận xét, phản hồi, tên thợ" />
          </label>
          <label>
            Mã hồ sơ thợ
            <Input type="number" min="1" name="worker" />
          </label>
          <label>
            Từ ngày
            <Input type="date" name="from" />
          </label>
          <label>
            Đến ngày
            <Input type="date" name="until" />
          </label>
          <Button type="submit">Tìm kiếm</Button>
        </form>
      )}
      {query.isPending ? (
        <AccountLoading>Đang tải đánh giá…</AccountLoading>
      ) : query.isError ? (
        <AccountFeedback error={query.error} retry={() => query.refetch()} />
      ) : (
        <>
          {!query.data.items.length && (
            <p className="rounded-2xl border bg-card p-6 text-sm text-muted-foreground">
              {Object.keys(filters).length || page
                ? 'Không có đánh giá phù hợp.'
                : query.data.summary
                  ? 'Chưa có nhận xét để hiển thị.'
                  : 'Chưa có đánh giá'}
            </p>
          )}
          {query.data.items.map((item) => (
            <ReviewItem key={item.id} scope={scope} item={item} />
          ))}
          <Pager page={page} more={query.data.more} change={setPage} />
        </>
      )}
    </section>
  );
}
