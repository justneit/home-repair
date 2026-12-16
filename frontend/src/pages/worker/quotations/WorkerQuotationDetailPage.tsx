import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  ArrowLeft,
  CalendarCheck,
  CalendarClock,
  Info,
  Pencil,
  Undo2,
  UserCheck,
} from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router';
import { ChatServiceLink } from '@/features/chat/ChatLinks';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { getApiError } from '@/features/auth/lib/error-messages';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { quotationKeys, workerQuotationsApi } from '@/features/quotations/api/quotations-api';
import { CustomerContactCard } from '@/features/quotations/components/CustomerContactCard';
import { PriceBreakdown } from '@/features/quotations/components/PriceBreakdown';
import { QuotationForm } from '@/features/quotations/components/QuotationForm';
import { QuotationHistory } from '@/features/quotations/components/QuotationHistory';
import { QuotationStatusBadge } from '@/features/quotations/components/QuotationStatusBadge';
import { WithdrawQuotationDialog } from '@/features/quotations/components/WithdrawQuotationDialog';
import {
  CLOSED_REASON_LABEL,
  appointmentLabel,
  formatDuration,
  formatMoney,
} from '@/features/quotations/lib/labels';
import { formValues } from '@/features/quotations/lib/quotation-form';
import { WORKER_ROUTES } from '@/features/quotations/worker-routes';
import type { QuotationPayload, WorkerQuotationDetail } from '@/features/quotations/types';
import { RequestStatusBadge } from '@/features/service-requests/components/RequestStatusBadge';
import { formatDateTime, scheduleLabel } from '@/features/service-requests/lib/labels';

export function WorkerQuotationDetailPage() {
  const id = Number(useParams().id);
  const valid = Number.isSafeInteger(id) && id > 0;
  const location = useLocation();
  const navigate = useNavigate();
  const client = useQueryClient();
  const [editing, setEditing] = useState(false);
  const [withdrawing, setWithdrawing] = useState(false);
  const [message, setMessage] = useState(
    () => (location.state as { message?: string } | null)?.message ?? '',
  );
  const query = useQuery({
    queryKey: quotationKeys.mineDetail(id),
    queryFn: () => workerQuotationsApi.get(id),
    enabled: valid,
  });
  const update = useMutation({
    mutationFn: (payload: QuotationPayload) => workerQuotationsApi.update(id, payload),
    async onSuccess(updated) {
      client.setQueryData(quotationKeys.mineDetail(updated.id), updated);
      await Promise.all([
        client.invalidateQueries({ queryKey: quotationKeys.mine, refetchType: 'none' }),
        client.invalidateQueries({ queryKey: quotationKeys.jobs, refetchType: 'none' }),
      ]);
      setEditing(false);
      setMessage('Đã cập nhật báo giá. Khách hàng sẽ thấy phiên bản mới.');
    },
    async onError(error) {
      if (getApiError(error)?.code?.endsWith('STATUS_CONFLICT')) {
        await client.invalidateQueries({ queryKey: quotationKeys.mineDetail(id) });
      }
    },
  });
  const notFound = !valid || getApiError(query.error)?.code === 'NOT_FOUND';
  const quotation = query.data;

  return (
    <section className="mx-auto grid w-full max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <Link
        to={WORKER_ROUTES.quotations}
        className={buttonVariants({ variant: 'ghost', size: 'sm', className: '-ml-2 w-fit' })}
      >
        <ArrowLeft aria-hidden="true" /> Báo giá của tôi
      </Link>
      {notFound ? (
        <Card>
          <CardContent className="grid justify-items-start gap-3">
            <h1 className="text-2xl font-bold">Không tìm thấy báo giá</h1>
            <p className="text-muted-foreground">
              Báo giá không tồn tại hoặc không thuộc tài khoản của bạn.
            </p>
            <Link to={WORKER_ROUTES.quotations} className={buttonVariants({ variant: 'outline' })}>
              Xem báo giá của tôi
            </Link>
          </CardContent>
        </Card>
      ) : query.isPending ? (
        <AccountLoading>Đang tải báo giá…</AccountLoading>
      ) : query.isError ? (
        <AccountFeedback error={query.error} retry={() => void query.refetch()} />
      ) : (
        quotation && (
          <>
            <PageHeader
              eyebrow={`Báo giá · ${quotation.request.category.name}`}
              title={<span className="wrap-anywhere">{quotation.request.title}</span>}
              description={`Gửi lúc ${formatDateTime(quotation.submittedAt)} · Phiên bản ${quotation.revision}`}
              actions={
                <>
                  <ChatServiceLink requestId={quotation.request.id} quotationId={quotation.id} />
                  <QuotationStatusBadge status={quotation.status} />
                  {quotation.editable && !editing && (
                    <>
                      <Button
                        variant="outline"
                        onClick={() => {
                          setMessage('');
                          update.reset();
                          setEditing(true);
                        }}
                      >
                        <Pencil aria-hidden="true" /> Chỉnh sửa
                      </Button>
                      <Button
                        variant="ghost"
                        className="text-destructive"
                        onClick={() => {
                          setMessage('');
                          setWithdrawing(true);
                        }}
                      >
                        <Undo2 aria-hidden="true" /> Rút báo giá
                      </Button>
                    </>
                  )}
                </>
              }
            />
            <AccountFeedback message={message} />
            <StatusAlert quotation={quotation} />

            <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
              <div className="grid min-w-0 gap-6">
                <Card>
                  <CardHeader>
                    <CardTitle as="h2" className="text-lg">
                      {editing ? 'Chỉnh sửa báo giá' : 'Nội dung báo giá'}
                    </CardTitle>
                  </CardHeader>
                  <CardContent>
                    {editing ? (
                      <QuotationForm
                        initial={formValues(quotation)}
                        submitLabel="Lưu báo giá"
                        pendingLabel="Đang lưu…"
                        pending={update.isPending}
                        error={update.error}
                        onSubmit={(payload) => update.mutateAsync(payload).catch(() => undefined)}
                        onCancel={() => setEditing(false)}
                      />
                    ) : (
                      <div className="grid gap-5">
                        <PriceBreakdown price={quotation.price} commission={quotation.commission} />
                        <p className="flex items-start gap-2 text-sm">
                          <CalendarClock
                            className="mt-0.5 size-4 shrink-0 text-primary"
                            aria-hidden="true"
                          />
                          <span>
                            Hẹn{' '}
                            <span className="font-semibold">
                              {appointmentLabel(quotation.appointment)}
                            </span>
                            , dự kiến {formatDuration(quotation.appointment.durationMinutes)}
                          </span>
                        </p>
                        <div className="grid gap-1 text-sm">
                          <p className="font-semibold">Cách xử lý</p>
                          <p className="wrap-anywhere whitespace-pre-line text-muted-foreground">
                            {quotation.approach}
                          </p>
                        </div>
                        {quotation.notes && (
                          <div className="grid gap-1 text-sm">
                            <p className="font-semibold">Ghi chú</p>
                            <p className="wrap-anywhere whitespace-pre-line text-muted-foreground">
                              {quotation.notes}
                            </p>
                          </div>
                        )}
                      </div>
                    )}
                  </CardContent>
                </Card>
              </div>

              <div className="grid min-w-0 gap-6">
                {quotation.customerContact && (
                  <CustomerContactCard contact={quotation.customerContact} />
                )}
                <Card>
                  <CardHeader>
                    <CardTitle as="h2" className="text-lg">
                      Yêu cầu
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="grid gap-4">
                    <dl className="grid gap-4 text-sm">
                      <Detail label="Trạng thái">
                        <RequestStatusBadge status={quotation.request.status} />
                      </Detail>
                      <Detail label="Khu vực">
                        {quotation.request.wardName}, {quotation.request.provinceName}
                      </Detail>
                      <Detail label="Thời gian khách mong muốn">
                        {scheduleLabel(quotation.request.schedule)}
                      </Detail>
                      <Detail label="Ngân sách tham khảo">
                        {quotation.request.estimatedBudget
                          ? formatMoney(quotation.request.estimatedBudget)
                          : 'Chưa đặt'}
                      </Detail>
                    </dl>
                    <Link
                      to={WORKER_ROUTES.job(quotation.request.id)}
                      className={buttonVariants({ variant: 'outline', className: 'w-fit' })}
                    >
                      Xem yêu cầu
                    </Link>
                  </CardContent>
                </Card>
                <Card>
                  <CardHeader>
                    <CardTitle as="h2" className="text-lg">
                      Lịch sử báo giá
                    </CardTitle>
                  </CardHeader>
                  <CardContent>
                    <QuotationHistory events={quotation.events} />
                  </CardContent>
                </Card>
              </div>
            </div>

            {withdrawing && (
              <WithdrawQuotationDialog
                quotation={quotation}
                onClose={() => setWithdrawing(false)}
                onWithdrawn={() => {
                  setWithdrawing(false);
                  setMessage('Đã rút báo giá.');
                  void navigate('.', { replace: true, state: null });
                }}
              />
            )}
          </>
        )
      )}
    </section>
  );
}

function StatusAlert({ quotation }: { quotation: WorkerQuotationDetail }) {
  if (quotation.status === 'ACCEPTED') {
    return (
      <Alert variant="success">
        <UserCheck aria-hidden="true" />
        <div className="grid justify-items-start gap-2">
          <p>
            Khách hàng đã chọn báo giá này
            {quotation.acceptedAt && ` lúc ${formatDateTime(quotation.acceptedAt)}`}. Lịch hẹn đã
            được xác nhận tự động; báo giá được giữ nguyên và không thể sửa hoặc rút.
          </p>
          <Link to={WORKER_ROUTES.bookings} className={buttonVariants({ size: 'sm' })}>
            <CalendarCheck aria-hidden="true" /> Xem lịch hẹn
          </Link>
        </div>
      </Alert>
    );
  }
  if (quotation.status === 'SUBMITTED' && !quotation.editable) {
    return null;
  }
  const text =
    quotation.status === 'CLOSED' && quotation.closedReason
      ? CLOSED_REASON_LABEL[quotation.closedReason]
      : quotation.status === 'WITHDRAWN'
        ? `Bạn đã rút báo giá${quotation.withdrawalReason ? `: ${quotation.withdrawalReason}` : '.'}`
        : null;
  if (!text) return null;
  return (
    <Alert>
      <Info aria-hidden="true" />
      <p className="wrap-anywhere">{text}</p>
    </Alert>
  );
}

function Detail({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="grid gap-0.5">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="wrap-anywhere">{children}</dd>
    </div>
  );
}
