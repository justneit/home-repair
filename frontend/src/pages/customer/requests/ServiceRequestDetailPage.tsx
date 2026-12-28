import { getApiError } from '@/features/auth/lib/error-messages';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { BookingReview } from '@/features/reviews/Reviews';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Ban, Info, Pencil, RotateCcw, UserCheck } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Link, useLocation, useNavigate } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { bookingKeys, customerBookingsApi } from '@/features/bookings/api/bookings-api';
import { BookingStatusBadge } from '@/features/bookings/components/BookingStatusBadge';
import { CustomerBookingPanel } from '@/features/bookings/components/CustomerBookingPanel';
import { CLOSURE_REASON_LABEL, timeRange } from '@/features/bookings/lib/labels';
import type { CustomerBooking } from '@/features/bookings/types';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import { quotationKeys } from '@/features/quotations/api/quotations-api';
import { CustomerQuotations } from '@/features/quotations/components/CustomerQuotations';
import {
  serviceRequestKeys,
  serviceRequestsApi,
} from '@/features/service-requests/api/service-requests-api';
import { useServiceRequest } from '@/features/service-requests/api/use-service-request';
import {
  BackToRequests,
  RequestNotFound,
} from '@/features/service-requests/components/RequestPageParts';
import { CancelRequestDialog } from '@/features/service-requests/components/CancelRequestDialog';
import { ProtectedAttachment } from '@/features/service-requests/components/ProtectedAttachment';
import { RequestHistory } from '@/features/service-requests/components/RequestHistory';
import { RequestStatusBadge } from '@/features/service-requests/components/RequestStatusBadge';
import {
  formatCalendarDate,
  formatDateTime,
  formatMoney,
  scheduleLabel,
} from '@/features/service-requests/lib/labels';
import { REQUEST_ROUTES } from '@/features/service-requests/request-routes';
import type { ServiceRequestDetail } from '@/features/service-requests/types';

/**
 * One page per request. Before a quotation is accepted it is about comparing quotations; once a
 * booking exists it becomes the service tracker, and the quotations, the original request and its
 * history move into collapsible sections.
 */
export function ServiceRequestDetailPage() {
  const { query, notFound } = useServiceRequest();
  const navigate = useNavigate();
  const client = useQueryClient();
  const location = useLocation();
  const [cancelling, setCancelling] = useState(false);
  const [reopening, setReopening] = useState(false);
  const [message, setMessage] = useState(
    () => (location.state as { message?: string } | null)?.message ?? '',
  );
  const request = query.data;
  // Bookings exist only for requests a worker was once assigned to.
  const hadBooking = Boolean(request?.events.some((event) => event.action === 'WORKER_ASSIGNED'));
  const bookings = useQuery({
    queryKey: bookingKeys.forRequest(request?.id ?? 0),
    queryFn: () => customerBookingsApi.listForRequest(request?.id ?? 0),
    enabled: Boolean(request) && hadBooking,
    refetchInterval: (query) =>
      query.state.data?.[0]?.status === 'ON_THE_WAY'
        ? 10000
        : query.state.data?.[0]?.status === 'CONFIRMED'
          ? 60000
          : false,
  });
  const list = bookings.data ?? [];
  // While the request is open again, every booking belongs to an earlier, cancelled attempt.
  const current =
    request && request.status !== 'OPEN' && request.status !== 'EXPIRED' ? list[0] : undefined;
  const previous = current ? list.slice(1) : list;

  return (
    <section className="mx-auto grid max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <BackToRequests />
      {notFound ? (
        <RequestNotFound />
      ) : query.isPending ? (
        <AccountLoading>Đang tải yêu cầu…</AccountLoading>
      ) : query.isError ? (
        <AccountFeedback error={query.error} retry={() => void query.refetch()} />
      ) : (
        request && (
          <>
            <PageHeader
              eyebrow={request.category.name}
              title={<span className="wrap-anywhere">{request.title}</span>}
              description={
                request.expiresAt
                  ? `Nhận báo giá đến ${formatDateTime(request.expiresAt)}`
                  : `Đăng lúc ${formatDateTime(request.createdAt)}`
              }
              actions={
                <>
                  <RequestStatusBadge status={request.status} />
                  {request.editable && (
                    <Link
                      to={REQUEST_ROUTES.edit(request.id)}
                      className={buttonVariants({ variant: 'outline' })}
                    >
                      <Pencil aria-hidden="true" /> Chỉnh sửa
                    </Link>
                  )}
                  {request.cancellable && (
                    <Button
                      variant="ghost"
                      className="text-destructive"
                      onClick={() => {
                        setMessage('');
                        setCancelling(true);
                      }}
                    >
                      <Ban aria-hidden="true" /> Hủy yêu cầu
                    </Button>
                  )}
                </>
              }
            />
            <AccountFeedback message={message} />
            <StatusNotice
              inactive={current?.closure?.reason === 'INACTIVE'}
              request={request}
              onReopen={() => {
                setMessage('');
                setReopening(true);
              }}
            />

            {hadBooking && bookings.isPending && (
              <AccountLoading>Đang tải lịch hẹn…</AccountLoading>
            )}
            {bookings.isError && (
              <AccountFeedback error={bookings.error} retry={() => void bookings.refetch()} />
            )}

            {current ? (
              <>
                <CustomerBookingPanel booking={current} onMessage={setMessage} />
                {current.status === 'COMPLETED' && (
                  <BookingReview key={current.id} booking={current.id} />
                )}
                <div className="grid gap-4">
                  <Collapsible title="Báo giá và so sánh thợ">
                    <CustomerQuotations request={request} onAccepted={setMessage} />
                  </Collapsible>
                  <Collapsible title="Chi tiết yêu cầu ban đầu">
                    <RequestDetails request={request} />
                  </Collapsible>
                  {previous.length > 0 && (
                    <Collapsible title={`Lịch hẹn trước đây (${previous.length})`}>
                      <PreviousBookings bookings={previous} />
                    </Collapsible>
                  )}
                  <Collapsible title="Lịch sử yêu cầu">
                    <RequestHistory events={request.events} />
                  </Collapsible>
                </div>
              </>
            ) : (
              <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
                <div className="grid min-w-0 gap-6">
                  <CustomerQuotations request={request} onAccepted={setMessage} />
                  <RequestDetails request={request} />
                </div>
                <div className="grid min-w-0 gap-6">
                  {previous.length > 0 && (
                    <Card>
                      <CardHeader>
                        <CardTitle as="h2" className="text-lg">
                          Lịch hẹn trước đây
                        </CardTitle>
                      </CardHeader>
                      <CardContent>
                        <PreviousBookings bookings={previous} />
                      </CardContent>
                    </Card>
                  )}
                  <Card>
                    <CardHeader>
                      <CardTitle as="h2" className="text-lg">
                        Lịch sử hoạt động
                      </CardTitle>
                    </CardHeader>
                    <CardContent>
                      <RequestHistory events={request.events} />
                    </CardContent>
                  </Card>
                </div>
              </div>
            )}

            {cancelling && (
              <CancelRequestDialog
                request={request}
                onClose={() => setCancelling(false)}
                onCancelled={() => {
                  setCancelling(false);
                  setMessage(
                    request.activeQuotationCount > 0
                      ? 'Đã hủy yêu cầu và đóng các báo giá đang chờ.'
                      : 'Đã hủy yêu cầu.',
                  );
                  void client.invalidateQueries({ queryKey: quotationKeys.received(request.id) });
                  void navigate('.', { replace: true, state: null });
                }}
              />
            )}
            {reopening && (
              <ReopenDialog
                request={request}
                onClose={() => setReopening(false)}
                onReopened={() => {
                  setReopening(false);
                  setMessage('Đã mở lại yêu cầu. Thợ phù hợp có thể gửi báo giá mới.');
                }}
              />
            )}
          </>
        )
      )}
    </section>
  );
}

function StatusNotice({
  inactive,
  request,
  onReopen,
}: {
  request: ServiceRequestDetail;
  inactive: boolean;
  onReopen: () => void;
}) {
  if (request.status === 'OPEN' && !request.editable) {
    return (
      <Alert>
        <Info aria-hidden="true" />
        <p>
          Yêu cầu đã có báo giá nên không thể chỉnh sửa để các thợ báo giá trên cùng thông tin. Nếu
          cần thay đổi, hãy hủy và đăng yêu cầu mới.
        </p>
      </Alert>
    );
  }
  if (request.status === 'ASSIGNED') {
    return (
      <Alert variant="success">
        <UserCheck aria-hidden="true" />
        <p>
          Bạn đã chọn thợ
          {request.assignedAt && ` lúc ${formatDateTime(request.assignedAt)}`}. Lịch hẹn đã được xác
          nhận tự động theo báo giá đã chọn.
        </p>
      </Alert>
    );
  }
  if (request.status === 'EXPIRED') {
    return (
      <Alert variant="warning">
        <RotateCcw aria-hidden="true" />
        <div className="grid justify-items-start gap-2">
          <p>Đã hết thời hạn tìm thợ. Bạn có thể chọn giờ mới để nhận báo giá lại.</p>
          {request.reopenable && <Button onClick={onReopen}>Đăng lại yêu cầu</Button>}
        </div>
      </Alert>
    );
  }
  if (request.status === 'WORKER_CANCELLED') {
    return (
      <Alert variant="warning">
        <RotateCcw aria-hidden="true" />
        <div className="grid justify-items-start gap-2">
          <p>
            {inactive
              ? 'Hệ thống đã đóng lịch quá hạn vì thợ chưa xuất phát.'
              : 'Thợ đã hủy lịch hẹn trước khi thực hiện.'}{' '}
            Bạn có thể mở lại yêu cầu để nhận báo giá từ thợ khác, hoặc hủy yêu cầu nếu không còn
            nhu cầu.
          </p>
          {request.reopenable && (
            <Button onClick={onReopen}>
              <RotateCcw aria-hidden="true" /> Mở lại yêu cầu để tìm thợ khác
            </Button>
          )}
        </div>
      </Alert>
    );
  }
  if (request.status === 'CANCELLED') {
    return (
      <Alert>
        <Ban aria-hidden="true" />
        <div>
          <p className="font-semibold">
            Yêu cầu đã hủy
            {request.cancelledAt && ` lúc ${formatDateTime(request.cancelledAt)}`}
          </p>
          {request.cancellationReason && (
            <p className="wrap-anywhere">Lý do: {request.cancellationReason}</p>
          )}
        </div>
      </Alert>
    );
  }
  return null;
}

function ReopenDialog({
  request,
  onClose,
  onReopened,
}: {
  request: ServiceRequestDetail;
  onClose: () => void;
  onReopened: () => void;
}) {
  const client = useQueryClient();
  const [preferredAt, setPreferredAt] = useState('');
  const reopen = useMutation({
    mutationFn: () =>
      preferredAt
        ? serviceRequestsApi.reopen(request.id, preferredAt)
        : serviceRequestsApi.reopen(request.id),
    async onSuccess(updated) {
      client.setQueryData(serviceRequestKeys.detail(updated.id), updated);
      await Promise.all([
        client.invalidateQueries({ queryKey: serviceRequestKeys.all, refetchType: 'none' }),
        client.invalidateQueries({ queryKey: quotationKeys.received(request.id) }),
        client.invalidateQueries({ queryKey: bookingKeys.forRequest(request.id) }),
      ]);
      onReopened();
    },
  });
  return (
    <ConfirmDialog
      title="Mở lại yêu cầu?"
      detail="Thợ phù hợp sẽ được thông báo. Chọn giờ mới hoặc để trống để nhận báo giá trong 7 ngày. Hệ thống vẫn lưu lịch sử yêu cầu."
      action="Mở lại yêu cầu"
      actionVariant="default"
      pendingLabel="Đang mở lại…"
      cancelLabel="Quay lại"
      pending={reopen.isPending}
      error={reopen.error}
      onCancel={onClose}
      onConfirm={() => {
        if (!reopen.isPending) reopen.mutate();
      }}
    >
      {getApiError(reopen.error)?.fieldErrors?.existingRequestId && (
        <Link
          className="font-semibold underline"
          to={REQUEST_ROUTES.detail(
            Number(getApiError(reopen.error)?.fieldErrors?.existingRequestId),
          )}
        >
          Xem yêu cầu đã đăng
        </Link>
      )}
      <Label htmlFor="replacement-date">Giờ mong muốn mới (giờ Việt Nam)</Label>
      <Input
        id="replacement-date"
        type="datetime-local"
        value={preferredAt}
        onChange={(event) => setPreferredAt(event.target.value)}
      />
      {getApiError(reopen.error)?.fieldErrors?.preferredAt && (
        <p role="alert" className="text-sm text-destructive">
          {getApiError(reopen.error)?.fieldErrors?.preferredAt}
        </p>
      )}
    </ConfirmDialog>
  );
}

function Collapsible({ title, children }: { title: string; children: ReactNode }) {
  return (
    <details className="group rounded-2xl border bg-card">
      <summary className="flex min-h-14 cursor-pointer items-center rounded-2xl px-5 text-lg font-bold outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40">
        {title}
      </summary>
      <div className="grid gap-6 px-4 pb-5 sm:px-5">{children}</div>
    </details>
  );
}

function PreviousBookings({ bookings }: { bookings: CustomerBooking[] }) {
  return (
    <ul className="grid gap-3">
      {bookings.map((booking) => (
        <li key={booking.id} className="grid gap-1 rounded-xl border p-3 text-sm">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <span className="font-semibold">{booking.worker.profile.displayName}</span>
            <BookingStatusBadge status={booking.status} />
          </div>
          <span className="text-muted-foreground">
            {timeRange(booking.appointment)}, {formatCalendarDate(booking.appointment.date)} ·{' '}
            {formatMoney(booking.price.total)}
          </span>
          {booking.closure && (
            <span className="wrap-anywhere">
              {CLOSURE_REASON_LABEL[booking.closure.reason]}
              {booking.closure.note && `: ${booking.closure.note}`}
            </span>
          )}
        </li>
      ))}
    </ul>
  );
}

function RequestDetails({ request }: { request: ServiceRequestDetail }) {
  return (
    <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
      <div className="grid min-w-0 gap-6">
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Mô tả vấn đề
            </CardTitle>
          </CardHeader>
          <CardContent>
            <p className="wrap-anywhere whitespace-pre-line">{request.description}</p>
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Ảnh và video
            </CardTitle>
          </CardHeader>
          <CardContent>
            {request.attachments.length > 0 ? (
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
                {request.attachments.map((attachment) => (
                  <ProtectedAttachment
                    key={attachment.id}
                    requestId={request.id}
                    attachment={attachment}
                  />
                ))}
              </div>
            ) : (
              <p className="text-sm text-muted-foreground">Không có tệp đính kèm.</p>
            )}
          </CardContent>
        </Card>
      </div>
      <Card>
        <CardHeader>
          <CardTitle as="h2" className="text-lg">
            Thông tin yêu cầu
          </CardTitle>
        </CardHeader>
        <CardContent>
          <dl className="grid gap-4 text-sm">
            <Detail label="Địa chỉ">
              {request.address.streetAddress}, {request.address.wardName},{' '}
              {request.address.provinceName}
              {request.address.notes && (
                <span className="block text-muted-foreground">{request.address.notes}</span>
              )}
            </Detail>
            <Detail label="Người liên hệ">
              {request.address.contactName} · {request.address.contactPhone}
            </Detail>
            <Detail label="Thời gian mong muốn">{scheduleLabel(request.schedule)}</Detail>
            <Detail label="Ngân sách tham khảo">
              {request.estimatedBudget ? formatMoney(request.estimatedBudget) : 'Chưa đặt'}
              <span className="block text-xs text-muted-foreground">
                Không phải giá dịch vụ đã chốt.
              </span>
            </Detail>
          </dl>
        </CardContent>
      </Card>
    </div>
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
