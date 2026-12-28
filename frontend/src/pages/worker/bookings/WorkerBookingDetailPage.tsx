import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { useArrivalCode } from '@/features/bookings/useArrivalCode';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  ArrowLeft,
  Ban,
  CalendarClock,
  ClipboardCheck,
  Clock,
  Hammer,
  History,
  MapPinCheck,
  MessageSquareWarning,
  Navigation,
  OctagonX,
  ReceiptText,
  UserX,
  XCircle,
} from 'lucide-react';
import { lazy, Suspense, useState, type ReactNode } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { getApiError } from '@/features/auth/lib/error-messages';
import { ChatServiceLink } from '@/features/chat/ChatLinks';
import { DisputeLink } from '@/features/disputes/DisputeLink';
import { bookingKeys, workerBookingsApi } from '@/features/bookings/api/bookings-api';
import { AdjustmentForm } from '@/features/bookings/components/AdjustmentForm';
import { BookingActivity } from '@/features/bookings/components/BookingActivity';
import { BookingProgress } from '@/features/bookings/components/BookingProgress';
import { BookingStatusBadge } from '@/features/bookings/components/BookingStatusBadge';
import { CompletionForm } from '@/features/bookings/components/CompletionForm';
import { CompletionReportCard } from '@/features/bookings/components/CompletionReportCard';
import {
  PendingAdjustment,
  PendingReschedule,
} from '@/features/bookings/components/PendingDecisions';
import { PriceSummary } from '@/features/bookings/components/PriceSummary';
import { InvoicePanel } from '@/features/finance/components/InvoicePanel';
import { ReasonDialog } from '@/features/bookings/components/ReasonDialog';
import { RescheduleDialog } from '@/features/bookings/components/RescheduleDialog';
import { BookingMapPreview } from '@/features/bookings/components/BookingMapPreview';
import {
  ACTOR_LABEL,
  CLOSURE_REASON_LABEL,
  WORKER_NEXT_STEP,
  formatDuration,
  timeRange,
} from '@/features/bookings/lib/labels';
import type { BookingOperation, WorkerBooking } from '@/features/bookings/types';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import { jobsApi, quotationKeys } from '@/features/quotations/api/quotations-api';
import { CustomerContactCard } from '@/features/quotations/components/CustomerContactCard';
import { WORKER_ROUTES } from '@/features/quotations/worker-routes';
import { ProtectedAttachment } from '@/features/service-requests/components/ProtectedAttachment';
import {
  formatCalendarDate,
  formatDateTime,
  formatMoney,
} from '@/features/service-requests/lib/labels';

const WorkerNavigation = lazy(() =>
  import('@/features/bookings/components/WorkerNavigation').then((module) => ({
    default: module.WorkerNavigation,
  })),
);

type Panel = 'adjustment' | 'completion' | null;
type Dialog =
  | { kind: 'start' }
  | { kind: 'withdrawAdjustment'; id: number }
  | { kind: 'acceptReschedule'; id: number }
  | { kind: 'rejectReschedule'; id: number }
  | { kind: 'withdrawReschedule'; id: number }
  | { kind: 'reschedule' }
  | { kind: 'cancel' }
  | { kind: 'noShow' }
  | { kind: 'terminate'; type: 'UNABLE_TO_REPAIR' | 'ADJUSTMENT_REJECTED' }
  | { kind: 'dispute' };

const PRIMARY: Partial<Record<BookingOperation, { label: string; icon: typeof Navigation }>> = {
  DEPART: { label: 'Bắt đầu di chuyển', icon: Navigation },
  ARRIVE: { label: 'Đã đến nơi', icon: MapPinCheck },
  START_WORK: { label: 'Bắt đầu sửa chữa', icon: Hammer },
  SUBMIT_COMPLETION: { label: 'Gửi kết quả sửa chữa', icon: ClipboardCheck },
};

/** Mobile-first booking page: one prominent action per status, everything else below. */
export function WorkerBookingDetailPage() {
  const id = Number(useParams().id);
  const valid = Number.isSafeInteger(id) && id > 0;
  const client = useQueryClient();
  const [params, setParams] = useSearchParams();
  const navigation = params.get('navigation') === '1';
  function setNavigation(open: boolean) {
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        if (open) next.set('navigation', '1');
        else next.delete('navigation');
        return next;
      },
      { replace: !open },
    );
  }
  const [panel, setPanel] = useState<Panel>(null);
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const [message, setMessage] = useState('');
  const query = useQuery({
    queryKey: bookingKeys.workerDetail(id),
    queryFn: () => workerBookingsApi.get(id),
    enabled: valid,
    refetchInterval: (current) =>
      current.state.data?.status === 'ON_THE_WAY'
        ? 15000
        : current.state.data?.status === 'CONFIRMED'
          ? 60000
          : false,
    refetchOnWindowFocus: navigation ? 'always' : true,
  });
  const action = useMutation({
    mutationFn: (run: () => Promise<WorkerBooking>) => run(),
    async onSuccess(updated) {
      client.setQueryData(bookingKeys.workerDetail(updated.id), updated);
      await client.invalidateQueries({ queryKey: bookingKeys.worker, refetchType: 'none' });
      await client.invalidateQueries({ queryKey: quotationKeys.mine, refetchType: 'none' });
    },
    async onError(error) {
      if (getApiError(error)?.status === 409) {
        await client.invalidateQueries({ queryKey: bookingKeys.workerDetail(id) });
      }
    },
  });
  const status = getApiError(query.error)?.status;
  const denied = (code?: number) => code === 401 || code === 403;
  const accessLost = denied(status) || denied(getApiError(action.error)?.status);
  const notFound = !valid || status === 404;
  const booking = query.data;

  function open(next: Dialog) {
    action.reset();
    setMessage('');
    setDialog(next);
  }

  function run(call: () => Promise<WorkerBooking>, success: string) {
    if (action.isPending) return;
    action.mutate(call, {
      onSuccess(updated) {
        if (
          booking?.status === 'CONFIRMED' &&
          updated.status === 'ON_THE_WAY' &&
          updated.destination
        ) {
          setNavigation(true);
        }
        if (navigation && (updated.status !== 'ON_THE_WAY' || updated.codeExpiresAt))
          setNavigation(false);
        setDialog(null);
        setPanel(null);
        setMessage(success);
      },
    });
  }

  if (navigation && booking?.status === 'ON_THE_WAY' && !notFound && !accessLost) {
    return (
      <Suspense fallback={<AccountLoading>Đang mở dẫn đường…</AccountLoading>}>
        <WorkerNavigation
          key={booking.id}
          booking={booking}
          pending={action.isPending}
          error={action.error ?? query.error}
          onReturn={() => setNavigation(false)}
          onArrive={() =>
            run(
              () => workerBookingsApi.arrive(id),
              'Đã báo khách. Hãy nhập mã khách cung cấp khi gặp mặt.',
            )
          }
        />
      </Suspense>
    );
  }

  return (
    <section className="mx-auto grid w-full max-w-6xl gap-6 px-4 pt-8 pb-28 sm:px-6 sm:pt-12 lg:pb-12">
      <Link
        to={WORKER_ROUTES.bookings}
        className={buttonVariants({ variant: 'ghost', size: 'sm', className: '-ml-2 w-fit' })}
      >
        <ArrowLeft aria-hidden="true" /> Lịch hẹn
      </Link>
      {notFound ? (
        <Card>
          <CardContent className="grid justify-items-start gap-3">
            <h1 className="text-2xl font-bold">Không tìm thấy lịch hẹn</h1>
            <p className="text-muted-foreground">
              Lịch hẹn không tồn tại hoặc không thuộc tài khoản của bạn.
            </p>
          </CardContent>
        </Card>
      ) : query.isPending ? (
        <AccountLoading>Đang tải lịch hẹn…</AccountLoading>
      ) : query.isError ? (
        <AccountFeedback error={query.error} retry={() => void query.refetch()} />
      ) : (
        booking && (
          <BookingDetail
            booking={booking}
            panel={panel}
            setPanel={(next) => {
              action.reset();
              setMessage('');
              setPanel(next);
            }}
            message={message}
            pending={action.isPending}
            error={dialog ? null : action.error}
            open={open}
            openNavigation={() => setNavigation(true)}
            run={run}
          />
        )
      )}
      {booking && dialog && (
        <Dialogs
          booking={booking}
          dialog={dialog}
          pending={action.isPending}
          error={action.error}
          onClose={() => setDialog(null)}
          run={run}
        />
      )}
    </section>
  );
}

function BookingDetail({
  booking,
  panel,
  setPanel,
  message,
  pending,
  error,
  open,
  openNavigation,
  run,
}: {
  booking: WorkerBooking;
  panel: Panel;
  setPanel: (panel: Panel) => void;
  message: string;
  pending: boolean;
  error: unknown;
  open: (dialog: Dialog) => void;
  openNavigation: () => void;
  run: (call: () => Promise<WorkerBooking>, success: string) => void;
}) {
  const [code, setCode] = useState('');
  const codeActive = useArrivalCode(booking.codeExpiresAt);
  const can = (operation: BookingOperation) => booking.actions.includes(operation);
  const id = booking.id;
  const pendingAdjustment = booking.adjustments.find((item) => item.status === 'PENDING');
  const lastAdjustment = booking.adjustments.at(-1);
  const rejected = lastAdjustment?.status === 'REJECTED' && can('TERMINATE');
  const pendingReschedule = booking.reschedules.find((item) => item.status === 'PENDING');
  const latestIssue =
    booking.status === 'IN_PROGRESS' && booking.reports.at(-1)?.status === 'ISSUE_REPORTED'
      ? booking.reports.at(-1)
      : undefined;
  const primary = (Object.keys(PRIMARY) as BookingOperation[]).find(can);

  function primaryAction() {
    if (primary === 'DEPART')
      run(() => workerBookingsApi.depart(id), 'Đã báo khách hàng bạn đang trên đường đến.');
    if (primary === 'ARRIVE' && codeActive)
      return run(() => workerBookingsApi.arrive(id, code), 'Đã xác nhận đến nơi.');
    if (primary === 'ARRIVE')
      run(
        () => workerBookingsApi.arrive(id),
        'Đã báo khách. Hãy nhập mã khách cung cấp khi gặp mặt.',
      );
    if (primary === 'START_WORK') open({ kind: 'start' });
    if (primary === 'SUBMIT_COMPLETION') setPanel('completion');
  }

  const more: { label: string; icon: typeof Ban; onClick: () => void; danger?: boolean }[] = [];
  if (can('PROPOSE_ADJUSTMENT') && panel !== 'adjustment')
    more.push({
      label: 'Đề xuất điều chỉnh giá',
      icon: ReceiptText,
      onClick: () => setPanel('adjustment'),
    });
  if (can('PROPOSE_RESCHEDULE'))
    more.push({
      label: 'Đề xuất đổi lịch',
      icon: CalendarClock,
      onClick: () => open({ kind: 'reschedule' }),
    });
  if (can('REPORT_CUSTOMER_NO_SHOW'))
    more.push({
      label: 'Báo khách vắng mặt',
      icon: UserX,
      onClick: () => open({ kind: 'noShow' }),
    });
  if (can('TERMINATE'))
    more.push({
      label: 'Không thể sửa, dừng dịch vụ',
      icon: OctagonX,
      onClick: () => open({ kind: 'terminate', type: 'UNABLE_TO_REPAIR' }),
      danger: true,
    });
  if (can('OPEN_DISPUTE'))
    more.push({
      label: 'Khiếu nại',
      icon: MessageSquareWarning,
      onClick: () => open({ kind: 'dispute' }),
      danger: true,
    });
  if (can('CANCEL'))
    more.push({
      label: 'Hủy lịch hẹn',
      icon: Ban,
      onClick: () => open({ kind: 'cancel' }),
      danger: true,
    });

  const primaryConfig = primary ? PRIMARY[primary] : undefined;

  return (
    <>
      <PageHeader
        eyebrow={booking.request.category.name}
        title={<span className="wrap-anywhere">{booking.request.title}</span>}
        description={`${timeRange(booking.appointment)}, ${formatCalendarDate(booking.appointment.date)}`}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <ChatServiceLink requestId={booking.request.id} bookingId={booking.id} />
            <DisputeLink side="worker" bookingId={booking.id} />
            <BookingStatusBadge status={booking.status} />
          </div>
        }
      />
      <AccountFeedback message={message} />

      <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
        <div className="grid min-w-0 gap-6">
          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Việc cần làm
              </CardTitle>
            </CardHeader>
            <CardContent className="grid gap-5">
              {!codeActive && (
                <p className="text-base font-semibold">{WORKER_NEXT_STEP[booking.status]}</p>
              )}
              {can('REQUEST_CONTACT') && (
                <Button
                  variant="outline"
                  disabled={pending}
                  onClick={() =>
                    run(() => workerBookingsApi.requestContact(id), 'Đã gửi thông báo cho khách.')
                  }
                >
                  Nhắc khách liên hệ
                </Button>
              )}
              <dl className="grid gap-3 rounded-2xl border bg-background p-4 text-sm sm:grid-cols-3">
                <Fact icon={CalendarClock} label="Ngày hẹn">
                  {formatCalendarDate(booking.appointment.date)}
                </Fact>
                <Fact icon={Clock} label="Khung giờ">
                  {timeRange(booking.appointment)}
                </Fact>
                <Fact icon={History} label="Thời lượng">
                  {formatDuration(booking.appointment.durationMinutes)}
                </Fact>
              </dl>

              {booking.closure && (
                <Alert variant={booking.status === 'DISPUTED' ? 'destructive' : 'default'}>
                  {booking.status === 'DISPUTED' ? (
                    <AlertTriangle aria-hidden="true" />
                  ) : (
                    <XCircle aria-hidden="true" />
                  )}
                  <div className="grid gap-1">
                    <p className="font-semibold">
                      {CLOSURE_REASON_LABEL[booking.closure.reason]} ·{' '}
                      {ACTOR_LABEL[booking.closure.closedBy]} ·{' '}
                      {formatDateTime(booking.closure.closedAt)}
                    </p>
                    {booking.closure.note && (
                      <p className="wrap-anywhere">Lý do: {booking.closure.note}</p>
                    )}
                  </div>
                </Alert>
              )}

              {latestIssue?.customerFeedback && (
                <Alert variant="warning">
                  <AlertTriangle aria-hidden="true" />
                  <p className="wrap-anywhere">
                    Khách hàng báo còn vấn đề: {latestIssue.customerFeedback}
                  </p>
                </Alert>
              )}

              {pendingAdjustment && (
                <PendingAdjustment
                  adjustment={pendingAdjustment}
                  title="Đang chờ khách hàng duyệt giá mới"
                >
                  {can('WITHDRAW_ADJUSTMENT') && (
                    <Button
                      variant="outline"
                      onClick={() => open({ kind: 'withdrawAdjustment', id: pendingAdjustment.id })}
                    >
                      Rút đề xuất
                    </Button>
                  )}
                </PendingAdjustment>
              )}

              {rejected && lastAdjustment && !pendingAdjustment && (
                <Alert variant="warning">
                  <ReceiptText aria-hidden="true" />
                  <div className="grid justify-items-start gap-2">
                    <p>
                      Khách hàng đã từ chối đề xuất #{lastAdjustment.proposalNumber}
                      {lastAdjustment.decisionNote && `: “${lastAdjustment.decisionNote}”`}. Bạn có
                      thể tiếp tục theo giá {formatMoney(booking.price.total)}, đề xuất lại, hoặc
                      dừng dịch vụ mà không thu phí kiểm tra.
                    </p>
                    <Button
                      variant="outline"
                      className="text-destructive"
                      onClick={() => open({ kind: 'terminate', type: 'ADJUSTMENT_REJECTED' })}
                    >
                      <OctagonX aria-hidden="true" /> Dừng vì không thống nhất giá
                    </Button>
                  </div>
                </Alert>
              )}

              {pendingReschedule && (
                <PendingReschedule
                  reschedule={pendingReschedule}
                  title={
                    pendingReschedule.proposedBy === 'CUSTOMER'
                      ? 'Khách hàng đề xuất đổi lịch hẹn'
                      : 'Bạn đã đề xuất đổi lịch, đang chờ khách hàng phản hồi'
                  }
                >
                  {pendingReschedule.proposedBy === 'CUSTOMER' && can('RESPOND_RESCHEDULE') && (
                    <>
                      <Button
                        onClick={() => open({ kind: 'acceptReschedule', id: pendingReschedule.id })}
                      >
                        Đồng ý lịch mới
                      </Button>
                      <Button
                        variant="outline"
                        onClick={() => open({ kind: 'rejectReschedule', id: pendingReschedule.id })}
                      >
                        Giữ lịch cũ
                      </Button>
                    </>
                  )}
                  {pendingReschedule.proposedBy === 'WORKER' && can('WITHDRAW_RESCHEDULE') && (
                    <Button
                      variant="outline"
                      onClick={() => open({ kind: 'withdrawReschedule', id: pendingReschedule.id })}
                    >
                      Rút đề xuất
                    </Button>
                  )}
                </PendingReschedule>
              )}

              {codeActive && primary === 'ARRIVE' && (
                <div className="grid gap-2">
                  <Label htmlFor="arrival-code">Mã xác nhận đến nơi từ khách</Label>
                  <Input
                    id="arrival-code"
                    autoComplete="one-time-code"
                    inputMode="numeric"
                    maxLength={6}
                    value={code}
                    onChange={(event) => setCode(event.target.value.replace(/[^0-9]/g, ''))}
                  />
                  <p className="text-sm">
                    Mã có hiệu lực 15 phút. Nếu chưa gặp khách, hãy liên hệ và chờ ít nhất 15 phút
                    kể từ giờ hẹn và lúc báo đến.
                  </p>
                </div>
              )}
              {primaryConfig && panel !== 'completion' && (
                <div className="fixed inset-x-0 bottom-0 z-20 border-t bg-card p-3 lg:static lg:z-auto lg:border-0 lg:bg-transparent lg:p-0">
                  {error ? (
                    <div className="mb-2">
                      <AccountFeedback error={error} />
                    </div>
                  ) : null}
                  <Button
                    size="lg"
                    className="w-full lg:w-auto"
                    disabled={pending || (codeActive && code.length !== 6)}
                    onClick={primaryAction}
                  >
                    <primaryConfig.icon aria-hidden="true" />
                    {pending
                      ? 'Đang cập nhật…'
                      : codeActive
                        ? 'Xác nhận mã đến nơi'
                        : primaryConfig.label}
                  </Button>
                </div>
              )}

              {booking.status === 'CONFIRMED' && <BookingMapPreview booking={booking} />}
              {booking.status === 'ON_THE_WAY' && !codeActive && (
                <Button variant="outline" className="w-fit" onClick={openNavigation}>
                  <Navigation aria-hidden="true" /> Mở dẫn đường
                </Button>
              )}
              <BookingProgress status={booking.status} milestones={booking.milestones} />
            </CardContent>
          </Card>

          {panel === 'adjustment' && (
            <AdjustmentForm
              price={booking.price}
              pending={pending}
              error={error}
              onCancel={() => setPanel(null)}
              onSubmit={(payload) =>
                run(
                  () => workerBookingsApi.proposeAdjustment(id, payload),
                  'Đã gửi đề xuất điều chỉnh giá. Chờ khách hàng đồng ý trước khi làm thêm.',
                )
              }
            />
          )}
          {panel === 'completion' && (
            <CompletionForm
              price={booking.price}
              pending={pending}
              error={error}
              onCancel={() => setPanel(null)}
              onSubmit={({ data, beforePhotos, afterPhotos }) =>
                run(
                  () => workerBookingsApi.submitCompletion(id, data, beforePhotos, afterPhotos),
                  'Đã gửi kết quả. Chờ khách hàng xác nhận hoàn thành.',
                )
              }
            />
          )}

          {booking.reports.length > 0 && (
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Kết quả đã gửi
                </CardTitle>
              </CardHeader>
              <CardContent className="grid gap-4">
                {[...booking.reports].reverse().map((report, index) => (
                  <CompletionReportCard
                    key={report.id}
                    report={report}
                    latest={index === 0}
                    photos={{
                      queryKey: (photoId) => bookingKeys.workerPhoto(id, photoId),
                      load: (photoId) => workerBookingsApi.photo(id, photoId),
                    }}
                  />
                ))}
              </CardContent>
            </Card>
          )}

          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Yêu cầu của khách hàng
              </CardTitle>
            </CardHeader>
            <CardContent className="grid gap-4">
              <p className="wrap-anywhere whitespace-pre-line">{booking.request.description}</p>
              {booking.request.attachments.length > 0 && (
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
                  {booking.request.attachments.map((attachment) => (
                    <ProtectedAttachment
                      key={attachment.id}
                      requestId={booking.request.id}
                      attachment={attachment}
                      source={{
                        queryKey: quotationKeys.jobAttachment(booking.request.id, attachment.id),
                        load: () => jobsApi.attachment(booking.request.id, attachment.id),
                      }}
                    />
                  ))}
                </div>
              )}
              <div className="grid gap-1 rounded-xl border bg-background p-3 text-sm">
                <p className="font-semibold">Cách xử lý trong báo giá</p>
                <p className="wrap-anywhere whitespace-pre-line">{booking.quotation.approach}</p>
                {booking.quotation.notes && (
                  <p className="wrap-anywhere text-muted-foreground">{booking.quotation.notes}</p>
                )}
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardContent className="pt-6">
              <details>
                <summary className="cursor-pointer rounded-lg text-lg font-bold outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40">
                  Hoạt động của lịch hẹn ({booking.events.length})
                </summary>
                <div className="mt-4">
                  <BookingActivity events={booking.events} />
                </div>
              </details>
            </CardContent>
          </Card>
        </div>

        <div className="grid min-w-0 gap-6">
          {booking.customerContact ? (
            <CustomerContactCard contact={booking.customerContact} />
          ) : (
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Khu vực
                </CardTitle>
              </CardHeader>
              <CardContent className="grid gap-1 text-sm">
                <p>
                  {booking.wardName}, {booking.provinceName}
                </p>
                <p className="text-muted-foreground">
                  Địa chỉ và số điện thoại không còn hiển thị sau khi lịch hẹn bị hủy.
                </p>
              </CardContent>
            </Card>
          )}
          {(booking.paymentStatus === 'PENDING' || booking.paymentStatus === 'PAID') && (
            <InvoicePanel bookingId={booking.id} side="worker" />
          )}
          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Giá và thu nhập
              </CardTitle>
            </CardHeader>
            <CardContent>
              <PriceSummary
                price={booking.price}
                quotation={booking.quotation}
                adjustments={booking.adjustments}
                settlement={booking.settlement}
                earnings={booking.earnings}
              />
            </CardContent>
          </Card>
          {more.length > 0 && (
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Thao tác khác
                </CardTitle>
              </CardHeader>
              <CardContent className="grid gap-2">
                {more.map(({ label, icon: Icon, onClick, danger }) => (
                  <Button
                    key={label}
                    variant="outline"
                    className={danger ? 'justify-start text-destructive' : 'justify-start'}
                    onClick={onClick}
                  >
                    <Icon aria-hidden="true" /> {label}
                  </Button>
                ))}
              </CardContent>
            </Card>
          )}
        </div>
      </div>
    </>
  );
}

function Dialogs({
  booking,
  dialog,
  pending,
  error,
  onClose,
  run,
}: {
  booking: WorkerBooking;
  dialog: Dialog;
  pending: boolean;
  error: unknown;
  onClose: () => void;
  run: (call: () => Promise<WorkerBooking>, success: string) => void;
}) {
  const id = booking.id;
  const shared = { pending, error, onClose };
  const confirm = { pending, error, onCancel: onClose, cancelLabel: 'Quay lại' };
  switch (dialog.kind) {
    case 'start':
      return (
        <ConfirmDialog
          {...confirm}
          title="Bắt đầu sửa chữa?"
          detail={`Bạn sẽ làm theo giá đã duyệt ${formatMoney(
            booking.price.total,
          )}. Nếu cần thêm việc hoặc vật tư, hãy đề xuất điều chỉnh giá và chờ khách đồng ý.`}
          action="Bắt đầu sửa chữa"
          actionVariant="default"
          pendingLabel="Đang cập nhật…"
          onConfirm={() => run(() => workerBookingsApi.start(id), 'Đã bắt đầu sửa chữa.')}
        />
      );
    case 'withdrawAdjustment':
      return (
        <ConfirmDialog
          {...confirm}
          title="Rút đề xuất điều chỉnh giá?"
          detail="Bạn tiếp tục làm theo giá đã duyệt trước đó."
          action="Rút đề xuất"
          actionVariant="default"
          pendingLabel="Đang rút…"
          onConfirm={() =>
            run(
              () => workerBookingsApi.withdrawAdjustment(id, dialog.id),
              'Đã rút đề xuất điều chỉnh giá.',
            )
          }
        />
      );
    case 'acceptReschedule':
      return (
        <ConfirmDialog
          {...confirm}
          title="Đồng ý lịch hẹn mới?"
          detail="Lịch hẹn sẽ được cập nhật nếu không trùng với lịch khác của bạn."
          action="Đồng ý lịch mới"
          actionVariant="default"
          pendingLabel="Đang xác nhận…"
          onConfirm={() =>
            run(() => workerBookingsApi.acceptReschedule(id, dialog.id), 'Đã đổi lịch hẹn.')
          }
        />
      );
    case 'rejectReschedule':
      return (
        <ReasonDialog
          {...shared}
          required={false}
          title="Giữ lịch hẹn cũ?"
          detail="Đề xuất đổi lịch của khách hàng sẽ bị từ chối."
          action="Giữ lịch cũ"
          actionVariant="default"
          label="Ghi chú cho khách hàng"
          onSubmit={(note) =>
            run(
              () => workerBookingsApi.rejectReschedule(id, dialog.id, note),
              'Đã giữ lịch hẹn cũ.',
            )
          }
        />
      );
    case 'withdrawReschedule':
      return (
        <ConfirmDialog
          {...confirm}
          title="Rút đề xuất đổi lịch?"
          detail="Lịch hẹn hiện tại được giữ nguyên."
          action="Rút đề xuất"
          actionVariant="default"
          pendingLabel="Đang rút…"
          onConfirm={() =>
            run(
              () => workerBookingsApi.withdrawReschedule(id, dialog.id),
              'Đã rút đề xuất đổi lịch.',
            )
          }
        />
      );
    case 'reschedule':
      return (
        <RescheduleDialog
          {...shared}
          appointment={booking.appointment}
          counterpart="khách hàng"
          onSubmit={(payload) =>
            run(
              () => workerBookingsApi.proposeReschedule(id, payload),
              'Đã gửi đề xuất đổi lịch. Lịch chỉ thay đổi khi khách hàng đồng ý.',
            )
          }
        />
      );
    case 'cancel':
      return (
        <ReasonDialog
          {...shared}
          title="Hủy lịch hẹn?"
          detail="Khách hàng sẽ được mở lại yêu cầu để chọn thợ khác. Địa chỉ và số điện thoại của khách sẽ không còn hiển thị."
          action="Hủy lịch hẹn"
          pendingLabel="Đang hủy…"
          quickReasons={[
            'Tôi bị ốm, không thể đến',
            'Có việc đột xuất',
            'Không đủ vật tư, thiết bị',
          ]}
          onSubmit={(reason) =>
            run(() => workerBookingsApi.cancel(id, reason ?? ''), 'Đã hủy lịch hẹn.')
          }
        />
      );
    case 'noShow':
      return (
        <ReasonDialog
          {...shared}
          title="Báo khách hàng vắng mặt?"
          detail="Lịch hẹn sẽ kết thúc với lý do khách vắng mặt. Không phát sinh phí."
          action="Báo vắng mặt"
          quickReasons={['Không có ai ở nhà và không liên lạc được khách']}
          onSubmit={(reason) =>
            run(
              () => workerBookingsApi.reportNoShow(id, reason ?? ''),
              'Đã ghi nhận khách hàng vắng mặt.',
            )
          }
        />
      );
    case 'terminate':
      return (
        <ReasonDialog
          {...shared}
          title={
            dialog.type === 'ADJUSTMENT_REJECTED'
              ? 'Dừng vì không thống nhất giá?'
              : 'Không thể sửa, dừng dịch vụ?'
          }
          detail="Dịch vụ sẽ dừng và không phát sinh phí cho khách hàng."
          action="Dừng dịch vụ"
          pendingLabel="Đang dừng…"
          onSubmit={(reason) =>
            run(
              () => workerBookingsApi.terminate(id, dialog.type, reason ?? ''),
              'Đã dừng dịch vụ.',
            )
          }
        />
      );
    case 'dispute':
      return (
        <ReasonDialog
          {...shared}
          title="Mở khiếu nại?"
          detail="Mọi thao tác trên lịch hẹn sẽ tạm dừng để Homivo xem xét."
          action="Mở khiếu nại"
          label="Nội dung khiếu nại"
          onSubmit={(reason) =>
            run(() => workerBookingsApi.dispute(id, reason ?? ''), 'Đã gửi khiếu nại.')
          }
        />
      );
  }
}

function Fact({
  icon: Icon,
  label,
  children,
}: {
  icon: typeof Clock;
  label: string;
  children: ReactNode;
}) {
  return (
    <div className="flex items-start gap-2">
      <Icon className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden="true" />
      <div className="grid gap-0.5">
        <dt className="text-muted-foreground">{label}</dt>
        <dd className="font-semibold">{children}</dd>
      </div>
    </div>
  );
}
