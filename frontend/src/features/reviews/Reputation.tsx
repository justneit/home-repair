import { useQuery } from '@tanstack/react-query';
import { Star, ChevronRight } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { labels, read, type Score, type Summary, type WorkerCard } from './api';

export function Rating({ score }: { score: Score }) {
  return (
    <span className="inline-flex items-center gap-1 text-sm font-semibold">
      {score.average === null ? (
        'Chưa có đánh giá'
      ) : (
        <>
          <Star className="size-4 fill-current text-warning-strong" aria-label="Điểm" />
          {score.average.toLocaleString('vi-VN')} / 5 · {score.count} đánh giá
        </>
      )}
    </span>
  );
}
export function WorkerRating({ id }: { id: number }) {
  const query = useQuery({
    queryKey: ['reviews', 'score', id],
    queryFn: () => read<Summary>('/v1/workers/' + id + '/reputation'),
    retry: false,
  });
  return query.data ? (
    <Link to={'/workers/' + id + '#reviews'} className="block hover:underline">
      <Rating score={query.data.score} />
    </Link>
  ) : (
    <span className="text-sm text-muted-foreground">
      {query.isPending ? 'Đang tải đánh giá…' : 'Không tải được điểm đánh giá'}
    </span>
  );
}
export function Reputation({ data }: { data: Summary }) {
  return (
    <Card>
      <CardContent className="grid gap-6 sm:grid-cols-2">
        <div className="grid content-center justify-items-start gap-3">
          <h2 className="text-xl font-bold">Đánh giá từ khách hàng</h2>
          <Rating score={data.score} />
          <p className="text-sm">
            {data.completed} lịch đã hoàn thành{' '}
            {data.completionRate !== null &&
              ' · Tỷ lệ hoàn thành ' + data.completionRate.toLocaleString('vi-VN') + '%'}
          </p>
          <div className="flex flex-wrap gap-2">
            {data.positiveTags.map((t) => (
              <Badge key={t} variant="muted">
                {labels[t]}
              </Badge>
            ))}
          </div>
        </div>
        <div className="grid gap-2">
          {[5, 4, 3, 2, 1].map((n) => (
            <div key={n} className="flex items-center gap-3 text-sm tabular-nums">
              {n} sao
              <div className="h-2 flex-1 overflow-hidden rounded-full bg-secondary">
                <div
                  className="h-full rounded-full bg-primary"
                  style={{ width: (100 * data.distribution[n]) / (data.score.count || 1) + '%' }}
                />
              </div>
              {data.distribution[n]}
            </div>
          ))}
        </div>
      </CardContent>
    </Card>
  );
}
export function Pager({
  page,
  more,
  change,
}: {
  page: number;
  more: boolean;
  change: (page: number) => void;
}) {
  return (
    (page > 0 || more) && (
      <nav aria-label="Phân trang" className="flex items-center justify-center gap-3 text-sm">
        <Button variant="outline" disabled={!page} onClick={() => change(page - 1)}>
          Trước
        </Button>
        Trang {page + 1}
        <Button variant="outline" disabled={!more} onClick={() => change(page + 1)}>
          Tiếp
        </Button>
      </nav>
    )
  );
}
export function WorkerDirectory({ preview = false }: { preview?: boolean }) {
  const [page, setPage] = useState(0);
  const query = useQuery({
    queryKey: ['reviews', 'directory', page],
    queryFn: () => read<WorkerCard[]>('/v1/workers', { page }),
    retry: false,
  });
  return (
    <section className="grid gap-4">
      {preview && <h2 className="text-xl font-bold">Thợ đã xác minh</h2>}
      {query.isPending ? (
        <p role="status">Đang tải danh sách thợ…</p>
      ) : query.isError ? (
        <div role="alert">
          Không tải được danh sách thợ.{' '}
          <Button variant="outline" onClick={() => query.refetch()}>
            Thử lại
          </Button>
        </div>
      ) : (
        <>
          {!query.data.length && <p>Chưa có hồ sơ thợ công khai.</p>}
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {query.data.slice(0, preview ? 3 : 12).map((w) => (
              <Link
                key={w.id}
                to={'/workers/' + w.id}
                className="grid gap-2 rounded-2xl border bg-card p-5 hover:border-primary"
              >
                <span className="flex items-center justify-between gap-3 font-bold wrap-anywhere">
                  {w.name}
                  <ChevronRight className="size-5 shrink-0" aria-hidden />
                </span>
                <span className="text-sm text-muted-foreground">{w.years} năm kinh nghiệm</span>
                <Rating score={w.score} />
              </Link>
            ))}
          </div>
          {!preview && <Pager page={page} more={query.data.length > 12} change={setPage} />}
        </>
      )}
    </section>
  );
}
