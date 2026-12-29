import {
  CalendarClock,
  ChevronRight,
  FileText,
  Image as ImageIcon,
  MapPin,
  Wallet,
} from 'lucide-react';
import { Link } from 'react-router';
import { Badge } from '@/components/ui/badge';
import { QuotationStatusBadge } from '@/features/quotations/components/QuotationStatusBadge';
import { WORKER_ROUTES } from '@/features/quotations/worker-routes';
import type { JobSummary } from '@/features/quotations/types';
import {
  formatMoney,
  formatShortDate,
  scheduleLabel,
} from '@/features/service-requests/lib/labels';

/** Scannable job card: what, where (approximate), when, budget and competition. */
export function JobCard({ job }: { job: JobSummary }) {
  return (
    <Link
      to={WORKER_ROUTES.job(job.id)}
      className="group grid gap-3 rounded-2xl border bg-card p-4 transition-colors outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40 sm:p-5"
    >
      <div className="flex flex-wrap items-center gap-2">
        <Badge variant="outline">{job.category.name}</Badge>
        {job.myQuotation && <QuotationStatusBadge status={job.myQuotation.status} />}
        <span className="ml-auto text-xs text-muted-foreground">
          Đăng ngày {formatShortDate(job.createdAt)}
        </span>
      </div>
      <div className="grid gap-1">
        <h2 className="text-lg font-bold wrap-anywhere">{job.title}</h2>
        <p className="text-sm text-success-strong">
          Đúng chuyên môn và khu vực{job.relevantExperience ? ' · Đã làm dịch vụ này' : ''}
          {job.schedule.type === 'SPECIFIC' ? ' · Trống lịch lúc bắt đầu' : ''}
        </p>
        <p className="line-clamp-2 text-sm wrap-anywhere text-muted-foreground">
          {job.descriptionPreview}
        </p>
      </div>
      <ul className="grid gap-x-4 gap-y-1.5 text-sm sm:flex sm:flex-wrap">
        <li className="flex items-center gap-1.5">
          <MapPin className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
          {job.wardName}, {job.provinceName}
        </li>
        <li className="flex items-center gap-1.5">
          <CalendarClock className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
          {scheduleLabel(job.schedule)}
        </li>
        <li className="flex items-center gap-1.5">
          <Wallet className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
          {job.estimatedBudget
            ? `Ngân sách ${formatMoney(job.estimatedBudget)}`
            : 'Chưa có ngân sách'}
        </li>
      </ul>
      <div className="flex items-center justify-between gap-3 border-t pt-3 text-sm">
        <span className="flex flex-wrap items-center gap-x-4 gap-y-1 text-muted-foreground">
          <span className="flex items-center gap-1.5">
            <FileText className="size-4" aria-hidden="true" />
            {job.quotationCount === 0 ? 'Chưa có báo giá' : `${job.quotationCount} báo giá`}
          </span>
          {job.photoCount + job.videoCount > 0 && (
            <span className="flex items-center gap-1.5">
              <ImageIcon className="size-4" aria-hidden="true" />
              {job.photoCount} ảnh{job.videoCount > 0 && `, ${job.videoCount} video`}
            </span>
          )}
        </span>
        <span className="flex items-center gap-1 font-semibold text-primary">
          {job.myQuotation ? 'Xem chi tiết' : 'Xem và báo giá'}
          <ChevronRight
            className="size-4 transition-transform group-hover:translate-x-0.5 motion-reduce:transition-none motion-reduce:group-hover:translate-x-0"
            aria-hidden="true"
          />
        </span>
      </div>
    </Link>
  );
}
