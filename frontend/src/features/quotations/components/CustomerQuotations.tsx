import {
  Explanation,
  MatchRating,
  MatchDistance,
  Recommendations,
} from '@/features/matching/Recommendations';
import { WorkerRating } from '@/features/reviews/Reputation';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowUpRight,
  BadgeCheck,
  ChevronDown,
  CalendarClock,
  CheckCircle2,
  Clock,
  FileText,
  Info,
  TrendingDown,
  UserCheck,
} from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { Alert } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { QuotationSortPicker } from './QuotationSortPicker';
import { getApiError } from '@/features/auth/lib/error-messages';
import { ChatServiceLink } from '@/features/chat/ChatLinks';
import { bookingKeys } from '@/features/bookings/api/bookings-api';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import { customerQuotationsApi, quotationKeys } from '@/features/quotations/api/quotations-api';
import { EstimateNotice } from '@/features/quotations/components/EstimateNotice';
import { PriceBreakdown } from '@/features/quotations/components/PriceBreakdown';
import { QuotationStatusBadge } from '@/features/quotations/components/QuotationStatusBadge';
import {
  CLOSED_REASON_LABEL,
  UNAVAILABLE_REASON_LABEL,
  appointmentLabel,
  formatDuration,
  formatMoney,
} from '@/features/quotations/lib/labels';
import type { CustomerQuotation, QuotationSort } from '@/features/quotations/types';
import { serviceRequestKeys } from '@/features/service-requests/api/service-requests-api';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import type { ServiceRequestDetail } from '@/features/service-requests/types';
import { workerProfileApi } from '@/features/worker-profile/api/worker-profile-api';
import { WorkerPhoto } from '@/features/worker-profile/components/WorkerPhoto';

/** Received quotations of the customer's request: compare, sort and accept one. */
export function CustomerQuotations({
  request,
  onAccepted,
}: {
  request: ServiceRequestDetail;
  onAccepted: (message: string) => void;
}) {
  const [sort, setSort] = useState<QuotationSort>('RECOMMENDED');
  const [choosing, setChoosing] = useState<CustomerQuotation | null>(null);
  const quotations = useQuery({
    queryKey: [...quotationKeys.received(request.id), sort],
    queryFn: () => customerQuotationsApi.list(request.id, sort),
    placeholderData: keepPreviousData,
    refetchInterval: request.status === 'OPEN' ? 60000 : false,
  });
  const items = quotations.data ?? [];
  const active = items.filter(
    (quotation) => quotation.status === 'SUBMITTED' && quotation.unavailableReason !== 'EXPIRED',
  );
  const lowest = minBy(active, (quotation) => quotation.price.estimatedTotal);
  const earliestId = [...active].sort((a, b) =>
    `${a.appointment.date}T${a.appointment.time}`.localeCompare(
      `${b.appointment.date}T${b.appointment.time}`,
    ),
  )[0]?.id;

  if (request.status === 'CANCELLED' && items.length === 0) return null;

  return (
    <>
      <Card className="gap-4">
        <CardHeader className="flex flex-wrap items-center justify-between gap-3 px-4 sm:px-6">
          <CardTitle as="h2" className="text-lg">
            Báo giá đã nhận{items.length > 0 && ` (${items.length})`}
          </CardTitle>
          {items.length > 1 && <QuotationSortPicker value={sort} onChange={setSort} />}
        </CardHeader>
        <CardContent className="grid min-w-0 gap-4 px-3 sm:px-6">
          {request.status === 'OPEN' && <EstimateNotice />}
          {quotations.isPending && <AccountLoading>Đang tải báo giá…</AccountLoading>}
          {quotations.isError && (
            <AccountFeedback error={quotations.error} retry={() => void quotations.refetch()} />
          )}
          {quotations.isSuccess && items.length === 0 && (
            <div className="grid justify-items-center gap-2 py-4 text-center">
              <IconTile icon={FileText} />
              <p className="font-semibold">Chưa có báo giá nào</p>
              <p className="max-w-md text-sm text-muted-foreground">
                Thợ phù hợp với dịch vụ và khu vực của bạn sẽ gửi báo giá tại đây. Bạn có thể so
                sánh và chọn thợ mà không cần thanh toán trước.
              </p>
            </div>
          )}
          {items.length > 0 && (
            <ul className="grid gap-4">
              {items.map((quotation) => (
                <li key={quotation.id}>
                  <QuotationCard
                    quotation={quotation}
                    requestId={request.id}
                    lowest={active.length > 1 && quotation.id === lowest?.id}
                    earliest={active.length > 1 && quotation.id === earliestId}
                    onChoose={() => setChoosing(quotation)}
                  />
                </li>
              ))}
            </ul>
          )}
        </CardContent>
        {choosing && (
          <AcceptQuotationDialog
            requestId={request.id}
            quotation={choosing}
            onClose={() => setChoosing(null)}
            onAccepted={() => {
              setChoosing(null);
              onAccepted(
                `Đã chọn ${choosing.worker.displayName}. Lịch hẹn đã được xác nhận, bạn có thể theo dõi tiến độ ngay tại đây.`,
              );
            }}
          />
        )}
      </Card>
      {request.status === 'OPEN' && !quotations.isPending && (
        <Recommendations
          id={request.id}
          quotedProfiles={items
            .filter((q) => q.status === 'SUBMITTED')
            .map((q) => q.worker.profileId)}
        />
      )}
    </>
  );
}

function QuotationCard({
  quotation,
  requestId,
  lowest,
  earliest,
  onChoose,
}: {
  quotation: CustomerQuotation;
  requestId: number;
  lowest: boolean;
  earliest: boolean;
  onChoose: () => void;
}) {
  const { worker } = quotation;
  const accepted = quotation.status === 'ACCEPTED';
  return (
    <article
      aria-label={`Báo giá của ${worker.displayName}`}
      className={
        accepted
          ? 'grid gap-4 rounded-2xl border border-success/40 bg-success/6 p-4 sm:p-5'
          : 'grid min-w-0 gap-4 rounded-2xl border p-4 sm:p-5'
      }
    >
      <header className="flex flex-wrap items-start gap-3 sm:items-center">
        <WorkerPhoto
          avatar
          className="size-12 sm:size-12"
          alt={`Ảnh hồ sơ của ${worker.displayName}`}
          queryKey={['public-worker-profile', String(worker.profileId), 'photo']}
          load={
            worker.hasProfilePhoto
              ? () => workerProfileApi.publicPhoto(String(worker.profileId))
              : undefined
          }
        />
        <div className="grid min-w-0 flex-1 basis-44 gap-1">
          <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
            <h3 className="font-heading text-lg font-bold wrap-anywhere">
              {worker.publicProfile ? (
                <Link
                  to={'/workers/' + worker.profileId}
                  aria-label="Xem hồ sơ thợ"
                  className="inline-flex items-center gap-1 underline-offset-4 hover:underline"
                >
                  {worker.displayName}
                  <ArrowUpRight aria-hidden="true" className="size-4 shrink-0" />
                </Link>
              ) : (
                worker.displayName
              )}
            </h3>
            {worker.verified && (
              <span className="inline-flex items-center gap-1 text-xs font-semibold text-success-strong">
                <BadgeCheck className="size-4" aria-hidden="true" />
                Đã xác minh
              </span>
            )}
          </div>
          <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-muted-foreground">
            {quotation.match ? (
              <MatchRating match={quotation.match} />
            ) : (
              worker.publicProfile && <WorkerRating id={worker.profileId} />
            )}
            {worker.yearsOfExperience !== null && (
              <span>{worker.yearsOfExperience} năm kinh nghiệm</span>
            )}
            {quotation.match && <MatchDistance match={quotation.match} />}
          </div>
        </div>
        <div className="flex flex-wrap gap-2 empty:hidden">
          {quotation.status !== 'SUBMITTED' && <QuotationStatusBadge status={quotation.status} />}
          {lowest && (
            <Badge variant="info">
              <TrendingDown aria-hidden="true" /> Giá thấp nhất
            </Badge>
          )}
          {earliest && (
            <Badge variant="info">
              <Clock aria-hidden="true" /> Hẹn sớm nhất
            </Badge>
          )}
        </div>
      </header>
      {quotation.match && (
        <Explanation match={quotation.match} recommended={quotation.recommended} />
      )}

      <div className="grid gap-4 sm:grid-cols-[1fr_auto] sm:items-center">
        <div className="flex items-start gap-2.5 text-sm">
          <CalendarClock className="mt-0.5 size-5 shrink-0 text-primary" aria-hidden="true" />
          <p>
            <span className="block font-semibold">{appointmentLabel(quotation.appointment)}</span>
            <span className="text-muted-foreground">
              Dự kiến {formatDuration(quotation.appointment.durationMinutes)}
            </span>
          </p>
        </div>
        <div className="flex flex-wrap items-center justify-between gap-x-2 sm:block sm:text-right">
          <p className="text-sm text-muted-foreground">Tổng ước tính</p>
          <p className="font-heading text-2xl font-bold text-primary tabular-nums">
            {formatMoney(quotation.price.estimatedTotal)}
          </p>
        </div>
      </div>
      {!!quotation.price.inspectionFee && (
        <p className="text-sm">
          Phí nếu dừng sau kiểm tra: <strong>{formatMoney(quotation.price.inspectionFee)}</strong>
        </p>
      )}
      <details className="group border-y text-sm">
        <summary className="flex min-h-11 cursor-pointer list-none items-center justify-between gap-2 font-semibold [&::-webkit-details-marker]:hidden">
          Cách xử lý và chi tiết chi phí
          <ChevronDown className="size-4 shrink-0 group-open:rotate-180" aria-hidden="true" />
        </summary>
        <div className="grid gap-3 pb-4">
          <p className="leading-relaxed wrap-anywhere whitespace-pre-line">{quotation.approach}</p>
          {quotation.notes && (
            <p className="wrap-anywhere whitespace-pre-line">
              <strong>Ghi chú</strong> · {quotation.notes}
            </p>
          )}
          <PriceBreakdown price={quotation.price} className="rounded-xl bg-background p-3" />
        </div>
      </details>
      <footer className="grid gap-3">
        <div className="flex flex-wrap items-center gap-2">
          {quotation.status === 'SUBMITTED' && (
            <RejectQuotation requestId={requestId} quotation={quotation} />
          )}
          <ChatServiceLink requestId={requestId} quotationId={quotation.id} />
          {quotation.acceptable && (
            <Button className="w-full sm:w-auto" onClick={onChoose}>
              <UserCheck aria-hidden="true" />
              Chọn thợ này
            </Button>
          )}
        </div>
        {!quotation.acceptable && <StatusNote quotation={quotation} />}
        <p className="flex flex-wrap justify-between gap-x-3 gap-y-1 text-xs text-muted-foreground">
          <span>
            {quotation.revision > 1
              ? 'Cập nhật lúc ' + formatDateTime(quotation.updatedAt)
              : 'Gửi lúc ' + formatDateTime(quotation.submittedAt)}
          </span>
          {quotation.acceptable && <span>Hiệu lực 48 giờ · Đặt trước ít nhất 30 phút</span>}
        </p>
      </footer>
    </article>
  );
}

function RejectQuotation({
  requestId,
  quotation,
}: {
  requestId: number;
  quotation: CustomerQuotation;
}) {
  const [confirm, setConfirm] = useState(false);
  const queries = useQueryClient();
  const reject = useMutation({
    mutationFn: () => customerQuotationsApi.reject(requestId, quotation.id, quotation.revision),
    onSuccess: async () => {
      setConfirm(false);
      await Promise.all([
        queries.invalidateQueries({ queryKey: quotationKeys.received(requestId) }),
        queries.invalidateQueries({ queryKey: ['chat'] }),
        queries.invalidateQueries({ queryKey: ['matching', requestId] }),
      ]);
    },
  });
  return (
    <>
      <Button
        size="sm"
        variant="ghost"
        className="mr-auto px-1 sm:px-3.5"
        onClick={() => {
          reject.reset();
          setConfirm(true);
        }}
      >
        Từ chối báo giá
      </Button>
      {confirm && (
        <ConfirmDialog
          title="Từ chối báo giá này?"
          detail="Cuộc trò chuyện với thợ sẽ chuyển sang chỉ xem. Bạn vẫn có thể xem các báo giá khác."
          action="Từ chối báo giá"
          pendingLabel="Đang cập nhật…"
          pending={reject.isPending}
          error={reject.error}
          onCancel={() => setConfirm(false)}
          onConfirm={() => reject.mutate()}
        />
      )}
    </>
  );
}

function StatusNote({ quotation }: { quotation: CustomerQuotation }) {
  if (quotation.status === 'ACCEPTED') {
    return (
      <p className="flex items-center gap-1.5 text-sm font-semibold text-success-strong">
        <CheckCircle2 className="size-4" aria-hidden="true" /> Bạn đã chọn báo giá này
      </p>
    );
  }
  const text =
    quotation.status === 'CLOSED' && quotation.closedReason
      ? CLOSED_REASON_LABEL[quotation.closedReason]
      : quotation.unavailableReason
        ? UNAVAILABLE_REASON_LABEL[quotation.unavailableReason]
        : null;
  if (!text) return null;
  return (
    <p className="flex items-center gap-1.5 text-sm text-muted-foreground">
      <Info className="size-4" aria-hidden="true" /> {text}
    </p>
  );
}

function AcceptQuotationDialog({
  requestId,
  quotation,
  onClose,
  onAccepted,
}: {
  requestId: number;
  quotation: CustomerQuotation;
  onClose: () => void;
  onAccepted: () => void;
}) {
  const client = useQueryClient();
  const accept = useMutation({
    mutationFn: () => customerQuotationsApi.accept(requestId, quotation.id, quotation.revision),
    async onSuccess() {
      await Promise.all([
        client.invalidateQueries({ queryKey: quotationKeys.received(requestId) }),
        client.invalidateQueries({ queryKey: serviceRequestKeys.detail(requestId) }),
        client.invalidateQueries({ queryKey: serviceRequestKeys.all, refetchType: 'none' }),
        client.invalidateQueries({ queryKey: bookingKeys.forRequest(requestId) }),
      ]);
      onAccepted();
    },
    async onError(error) {
      // A changed or closed quotation: show the current state behind the dialog.
      if (getApiError(error)) {
        await client.invalidateQueries({ queryKey: quotationKeys.received(requestId) });
        await client.invalidateQueries({ queryKey: serviceRequestKeys.detail(requestId) });
      }
    },
  });

  return (
    <ConfirmDialog
      title={`Chọn ${quotation.worker.displayName}?`}
      detail={`Tổng ước tính ${formatMoney(quotation.price.estimatedTotal)}, hẹn ${appointmentLabel(
        quotation.appointment,
      )}. ${quotation.price.inspectionFee ? `Nếu bạn chủ động dừng sau kiểm tra, phí là ${formatMoney(quotation.price.inspectionFee)}. ` : ''}Lịch hẹn được xác nhận ngay, các báo giá khác sẽ được đóng và yêu cầu không nhận thêm báo giá.`}
      action="Xác nhận chọn thợ"
      actionVariant="default"
      pendingLabel="Đang xác nhận…"
      cancelLabel="Xem lại"
      pending={accept.isPending}
      error={accept.error}
      onCancel={onClose}
      onConfirm={() => {
        if (!accept.isPending) accept.mutate();
      }}
    >
      {getApiError(accept.error)?.code === 'CUSTOMER_PAYMENT_OVERDUE' && (
        <Link to="/customer/payments" className="font-semibold underline">
          Xem hóa đơn cần thanh toán
        </Link>
      )}
      <Alert variant="info">
        <Info aria-hidden="true" />
        <p>
          Giá có thể điều chỉnh sau khi thợ kiểm tra tại chỗ, nhưng chỉ khi bạn đồng ý. Không cần
          thanh toán trước hay đặt cọc.
        </p>
      </Alert>
    </ConfirmDialog>
  );
}

function minBy<T>(items: T[], value: (item: T) => number) {
  return items.reduce<T | undefined>(
    (best, item) => (best === undefined || value(item) < value(best) ? item : best),
    undefined,
  );
}
