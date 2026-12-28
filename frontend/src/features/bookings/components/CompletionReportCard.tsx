import { useQuery, type QueryKey } from '@tanstack/react-query';
import { AlertCircle, Loader2 } from 'lucide-react';
import type { ReactNode } from 'react';
import { BlobImage } from '@/components/BlobImage';
import { Badge } from '@/components/ui/badge';
import type { CompletionPhoto, CompletionReport, ReportStatus } from '@/features/bookings/types';
import { formatDateTime, formatMoney } from '@/features/service-requests/lib/labels';

const REPORT_STATUS: Record<
  ReportStatus,
  { label: string; variant: 'info' | 'success' | 'warning' | 'muted' }
> = {
  SUBMITTED: { label: 'Chờ khách hàng xác nhận', variant: 'info' },
  CONFIRMED: { label: 'Khách hàng đã xác nhận', variant: 'success' },
  ISSUE_REPORTED: { label: 'Khách hàng báo còn vấn đề', variant: 'warning' },
  CLOSED: { label: 'Đã đóng', variant: 'muted' },
};

export interface PhotoSource {
  queryKey: (photoId: number) => QueryKey;
  load: (photoId: number) => Promise<Blob>;
}

/** The worker's repair report: what was done, the final costs, warranty and private photos. */
export function CompletionReportCard({
  report,
  photos,
  latest,
}: {
  report: CompletionReport;
  photos: PhotoSource;
  latest: boolean;
}) {
  const status = REPORT_STATUS[report.status];
  const before = report.photos.filter((photo) => photo.phase === 'BEFORE');
  const after = report.photos.filter((photo) => photo.phase === 'AFTER');
  return (
    <article className="grid gap-4 rounded-2xl border bg-card p-4 sm:p-5">
      <header className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="font-bold">
          {latest ? 'Kết quả sửa chữa' : 'Kết quả đã gửi trước đó'}
          <span className="block text-xs font-normal text-muted-foreground">
            Gửi lúc {formatDateTime(report.submittedAt)}
          </span>
        </h3>
        <Badge variant={status.variant}>{status.label}</Badge>
      </header>
      <dl className="grid gap-3 text-sm">
        <Item label="Công việc đã làm">{report.workSummary}</Item>
        {report.notes && <Item label="Ghi chú">{report.notes}</Item>}
        <Item label="Bảo hành">{report.warrantyInfo || 'Không có thông tin bảo hành.'}</Item>
        <Item label="Chi phí cuối cùng">
          Tiền công {formatMoney(report.laborCost)} · Vật tư {formatMoney(report.materialCost)} ·{' '}
          <strong>Tổng {formatMoney(report.total)}</strong>
        </Item>
        {report.customerFeedback && (
          <Item label="Phản hồi của khách hàng">{report.customerFeedback}</Item>
        )}
      </dl>
      {before.length > 0 && <PhotoGrid title="Ảnh trước khi sửa" items={before} source={photos} />}
      {after.length > 0 && <PhotoGrid title="Ảnh sau khi sửa" items={after} source={photos} />}
    </article>
  );
}

function Item({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="grid gap-0.5">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="wrap-anywhere whitespace-pre-line">{children}</dd>
    </div>
  );
}

function PhotoGrid({
  title,
  items,
  source,
}: {
  title: string;
  items: CompletionPhoto[];
  source: PhotoSource;
}) {
  return (
    <section className="grid gap-2">
      <h4 className="text-sm font-semibold">{title}</h4>
      <ul className="grid grid-cols-3 gap-2 sm:grid-cols-4">
        {items.map((photo, index) => (
          <li key={photo.id}>
            <PrivatePhoto photo={photo} source={source} alt={`${title} ${index + 1}`} />
          </li>
        ))}
      </ul>
    </section>
  );
}

/** Loaded with the bearer token; the photos have no public URL. */
export function PrivatePhoto({
  photo,
  source,
  alt,
}: {
  photo: Pick<CompletionPhoto, 'id'>;
  source: PhotoSource;
  alt: string;
}) {
  const query = useQuery({
    queryKey: source.queryKey(photo.id),
    queryFn: () => source.load(photo.id),
    staleTime: Infinity,
    gcTime: 5 * 60_000,
  });
  return (
    <div className="grid aspect-square place-items-center overflow-hidden rounded-xl border bg-muted">
      {query.isPending && (
        <Loader2
          className="size-5 text-muted-foreground motion-safe:animate-spin"
          aria-label="Đang tải ảnh"
        />
      )}
      {query.isError && (
        <AlertCircle className="size-5 text-destructive" aria-label="Không tải được ảnh" />
      )}
      {query.data && <BlobImage blob={query.data} alt={alt} className="size-full object-contain" />}
    </div>
  );
}
