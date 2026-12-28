import { WorkerRating } from '@/features/reviews/Reputation';
import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  BadgeCheck,
  CalendarClock,
  CheckCircle2,
  Clock,
  FileText,
  Info,
  Sparkles,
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
import { NativeSelect } from '@/components/ui/native-select';
import { aiApi } from '@/features/ai/api/ai-api';
import {
  AiPriceLevelBadge,
  AiQuotationRangeBanner,
} from '@/features/ai/components/AiQuotationReference';
import type { AiAnalyzeResponse } from '@/features/ai/types';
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
  QUOTATION_SORT_OPTIONS,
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
  const [sort, setSort] = useState<QuotationSort>('PRICE');
  const [choosing, setChoosing] = useState<CustomerQuotation | null>(null);
  const aiBenchmark = useMutation({
    mutationFn: () =>
      aiApi.analyze({
        description: request.description,
        selectedCategoryId: request.category.id,
      }),
  });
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
    <Card>
      <CardHeader className="flex flex-wrap items-center justify-between gap-3">
        <CardTitle as="h2" className="text-lg">
          Báo giá đã nhận{items.length > 0 && ` (${items.length})`}
        </CardTitle>
        <div className="flex flex-wrap items-center gap-2.5">
          {items.length > 0 && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              disabled={aiBenchmark.isPending}
              onClick={() => aiBenchmark.mutate()}
            >
              <Sparkles aria-hidden="true" />
              {aiBenchmark.isPending ? 'Đang đối chiếu AI…' : 'Đối chiếu giá AI'}
            </Button>
          )}
          {items.length > 1 && (
            <div className="flex items-center gap-2">
              <label htmlFor="quotation-sort" className="text-sm font-semibold">
                Sắp xếp
              </label>
              <NativeSelect
                id="quotation-sort"
                value={sort}
                onChange={(event) => setSort(event.target.value as QuotationSort)}
                className="h-10 w-auto"
              >
                {QUOTATION_SORT_OPTIONS.map(({ value, label }) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </NativeSelect>
            </div>
          )}
        </div>
      </CardHeader>
      <CardContent className="grid gap-4">
        {request.status === 'OPEN' && <EstimateNotice />}
        {aiBenchmark.data && <AiQuotationRangeBanner analysis={aiBenchmark.data} />}
        {quotations.isPending && <AccountLoading>Đang tải báo giá…</AccountLoading>}
        {quotations.isError && (
          <AccountFeedback error={quotations.error} retry={() => void quotations.refetch()} />
        )}
        {quotations.isSuccess && items.length === 0 && (
          <div className="grid justify-items-center gap-2 py-4 text-center">
            <IconTile icon={FileText} />
            <p className="font-semibold">Chưa có báo giá nào</p>
            <p className="max-w-md text-sm text-muted-foreground">
              Thợ phù hợp với dịch vụ và khu vực của bạn sẽ gửi báo giá tại đây. Bạn có thể so sánh
              và chọn thợ mà không cần thanh toán trước.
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
                  aiAnalysis={aiBenchmark.data}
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
  );
}

function QuotationCard({
  quotation,
  requestId,
  lowest,
  earliest,
  aiAnalysis,
  onChoose,
}: {
  quotation: CustomerQuotation;
  requestId: number;
  lowest: boolean;
  earliest: boolean;
  aiAnalysis?: AiAnalyzeResponse;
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
          : 'grid gap-4 rounded-2xl border p-4 sm:p-5'
      }
    >
      <header className="flex flex-wrap items-center gap-3">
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
        <div className="grid min-w-0 flex-1 gap-1">
          <h3 className="font-bold wrap-anywhere">{worker.displayName}</h3>
          {worker.publicProfile && <WorkerRating id={worker.profileId} />}
          <p className="flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-muted-foreground">
            {worker.yearsOfExperience !== null && (
              <span>{worker.yearsOfExperience} năm kinh nghiệm</span>
            )}
            {worker.verified && (
              <span className="flex items-center gap-1 text-success-strong">
                <BadgeCheck className="size-4" aria-hidden="true" /> Đã xác minh
              </span>
            )}
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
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
          <AiPriceLevelBadge quotedTotal={quotation.price.estimatedTotal} analysis={aiAnalysis} />
        </div>
      </header>

      <div className="grid gap-4 md:grid-cols-[minmax(0,1fr)_minmax(0,18rem)]">
        <div className="grid content-start gap-3 text-sm">
          <p className="flex items-start gap-2">
            <CalendarClock className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden="true" />
            <span>
              <span className="font-semibold">{appointmentLabel(quotation.appointment)}</span>
              <span className="block text-muted-foreground">
                Dự kiến {formatDuration(quotation.appointment.durationMinutes)}
              </span>
            </span>
          </p>
          <div>
            <p className="font-semibold">Cách xử lý</p>
            <p className="wrap-anywhere whitespace-pre-line text-muted-foreground">
              {quotation.approach}
            </p>
          </div>
          {quotation.notes && (
            <div>
              <p className="font-semibold">Ghi chú</p>
              <p className="wrap-anywhere whitespace-pre-line text-muted-foreground">
                {quotation.notes}
              </p>
            </div>
          )}
        </div>
        <PriceBreakdown price={quotation.price} className="content-start" />
      </div>

      <footer className="flex flex-wrap items-center justify-between gap-3 border-t pt-3">
        <p className="text-xs text-muted-foreground">
          {quotation.revision > 1
            ? `Cập nhật lúc ${formatDateTime(quotation.updatedAt)}`
            : `Gửi lúc ${formatDateTime(quotation.submittedAt)}`}
        </p>
        <div className="flex flex-wrap items-center gap-2">
          {worker.publicProfile && (
            <Link
              to={`/workers/${worker.profileId}`}
              className="text-sm font-semibold text-primary underline-offset-4 outline-none hover:underline focus-visible:ring-[3px] focus-visible:ring-ring/40"
            >
              Xem hồ sơ thợ
            </Link>
          )}
          <ChatServiceLink requestId={requestId} quotationId={quotation.id} />
          {quotation.status === 'SUBMITTED' && (
            <RejectQuotation requestId={requestId} quotation={quotation} />
          )}
          {quotation.acceptable && (
            <p className="text-sm">
              Báo giá có hiệu lực 48 giờ từ lần cập nhật cuối và cần đặt trước ít nhất 30 phút.
            </p>
          )}
          {quotation.acceptable ? (
            <Button onClick={onChoose}>
              <UserCheck aria-hidden="true" /> Chọn thợ này
            </Button>
          ) : (
            <StatusNote quotation={quotation} />
          )}
        </div>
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
      ]);
    },
  });
  return (
    <>
      <Button
        size="sm"
        variant="ghost"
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
