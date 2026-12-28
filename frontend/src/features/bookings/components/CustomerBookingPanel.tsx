import { useArrivalCode } from '@/features/bookings/useArrivalCode';
import { PrivatePhoto } from '@/features/bookings/components/CompletionReportCard';
import { WorkerRating } from '@/features/reviews/Reputation';
import { ChatServiceLink } from '@/features/chat/ChatLinks';
import { DisputeLink } from '@/features/disputes/DisputeLink';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  Ban,
  CalendarClock,
  CheckCircle2,
  Clock,
  History,
  MessageSquareWarning,
  Phone,
  UserX,
  XCircle,
} from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { Link } from 'react-router';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { getApiError } from '@/features/auth/lib/error-messages';
import { bookingKeys, customerBookingsApi } from '@/features/bookings/api/bookings-api';
import { BookingActivity } from '@/features/bookings/components/BookingActivity';
import { BookingProgress } from '@/features/bookings/components/BookingProgress';
import { BookingStatusBadge } from '@/features/bookings/components/BookingStatusBadge';
import { CompletionReportCard } from '@/features/bookings/components/CompletionReportCard';
import {
  PendingAdjustment,
  PendingReschedule,
} from '@/features/bookings/components/PendingDecisions';
import { PriceSummary } from '@/features/bookings/components/PriceSummary';
import { InvoicePanel } from '@/features/finance/components/InvoicePanel';
import { ReasonDialog } from '@/features/bookings/components/ReasonDialog';
import { RescheduleDialog } from '@/features/bookings/components/RescheduleDialog';
import {
  ACTOR_LABEL,
  CLOSURE_REASON_LABEL,
  CUSTOMER_NEXT_STEP,
  formatDuration,
  timeRange,
} from '@/features/bookings/lib/labels';
import type { CustomerBooking } from '@/features/bookings/types';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import { serviceRequestKeys } from '@/features/service-requests/api/service-requests-api';
import {
  formatCalendarDate,
  formatDateTime,
  formatMoney,
} from '@/features/service-requests/lib/labels';
import { workerProfileApi } from '@/features/worker-profile/api/worker-profile-api';
import { WorkerPhoto } from '@/features/worker-profile/components/WorkerPhoto';

type Dialog =
  | { kind: 'confirmCompletion' }
  | { kind: 'reportIssue' }
  | { kind: 'approveAdjustment'; id: number }
  | { kind: 'rejectAdjustment'; id: number }
  | { kind: 'acceptReschedule'; id: number }
  | { kind: 'rejectReschedule'; id: number }
  | { kind: 'withdrawReschedule'; id: number }
  | { kind: 'reschedule' }
  | { kind: 'cancel' }
  | { kind: 'noShow' }
  | { kind: 'decline' }
  | { kind: 'dispute' };

/** Runs one booking action and refreshes the booking and its request. */
function useCustomerBookingAction(requestId: number) {
  const client = useQueryClient();
  const refresh = () =>
    Promise.all([
      client.invalidateQueries({ queryKey: bookingKeys.forRequest(requestId) }),
      client.invalidateQueries({ queryKey: serviceRequestKeys.detail(requestId) }),
      client.invalidateQueries({ queryKey: serviceRequestKeys.all, refetchType: 'none' }),
    ]);
  return useMutation({
    mutationFn: (run: () => Promise<CustomerBooking>) => run(),
    onSuccess: refresh,
    async onError(error) {
      // The booking changed meanwhile: show the current state behind the dialog.
      if (getApiError(error)?.status === 409) await refresh();
    },
  });
}

/**
 * Service tracking of an accepted request: status and next step, appointment, progress, the
 * worker, prices and decisions waiting for the customer.
 */
export function CustomerBookingPanel({
  booking,
  onMessage,
}: {
  booking: CustomerBooking;
  onMessage: (message: string) => void;
}) {
  const codeActive = useArrivalCode(booking.codeExpiresAt);
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const action = useCustomerBookingAction(booking.requestId);
  const can = (operation: CustomerBooking['actions'][number]) =>
    booking.actions.includes(operation);
  const pendingAdjustment = booking.adjustments.find((item) => item.status === 'PENDING');
  const pendingReschedule = booking.reschedules.find((item) => item.status === 'PENDING');
  const latestReport = booking.reports.at(-1);
  const worker = booking.worker.profile;

  function open(next: Dialog) {
    action.reset();
    onMessage('');
    setDialog(next);
  }

  function run(call: () => Promise<CustomerBooking>, message: string) {
    if (action.isPending) return;
    action.mutate(call, {
      onSuccess() {
        setDialog(null);
        onMessage(message);
      },
    });
  }

  const id = booking.id;
  const shared = { pending: action.isPending, error: action.error, onClose: () => setDialog(null) };
  const otherActions: { label: string; icon: typeof Ban; dialog: Dialog; danger?: boolean }[] = [];
  if (can('PROPOSE_RESCHEDULE'))
    otherActions.push({
      label: 'Đổi lịch hẹn',
      icon: CalendarClock,
      dialog: { kind: 'reschedule' },
    });
  if (can('DECLINE_REPAIR'))
    otherActions.push({ label: 'Không sửa nữa', icon: XCircle, dialog: { kind: 'decline' } });
  if (can('REPORT_WORKER_NO_SHOW'))
    otherActions.push({ label: 'Báo thợ không đến', icon: UserX, dialog: { kind: 'noShow' } });
  if (can('OPEN_DISPUTE'))
    otherActions.push({
      label: 'Khiếu nại',
      icon: MessageSquareWarning,
      dialog: { kind: 'dispute' },
      danger: true,
    });
  if (can('CANCEL'))
    otherActions.push({
      label: 'Hủy lịch hẹn',
      icon: Ban,
      dialog: { kind: 'cancel' },
      danger: true,
    });

  return (
    <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
      <div className="grid min-w-0 gap-6">
        <Card>
          <CardHeader className="flex flex-wrap items-center justify-between gap-3">
            <CardTitle as="h2" className="text-lg">
              Theo dõi dịch vụ
            </CardTitle>
            <div className="flex flex-wrap items-center gap-2">
              <ChatServiceLink requestId={booking.requestId} bookingId={booking.id} />
              <DisputeLink side="customer" bookingId={booking.id} />
              <BookingStatusBadge status={booking.status} />
            </div>
          </CardHeader>
          <CardContent className="grid gap-5">
            {can('REQUEST_CONTACT') && (
              <Button
                variant="outline"
                disabled={action.isPending}
                onClick={() =>
                  run(() => customerBookingsApi.requestContact(id), 'Đã gửi thông báo cho thợ.')
                }
              >
                Nhắc thợ liên hệ
              </Button>
            )}
            {codeActive && booking.arrivalCode ? (
              <Alert variant="warning">
                <div>
                  Chỉ đọc mã khi bạn đã gặp đúng thợ. Mã xác nhận đến nơi{' '}
                  <strong className="text-lg tracking-widest">{booking.arrivalCode}</strong> có hiệu
                  lực 15 phút.
                </div>
              </Alert>
            ) : (
              <p className="text-base font-semibold">{CUSTOMER_NEXT_STEP[booking.status]}</p>
            )}
            {latestReport?.status === 'ISSUE_REPORTED' && can('PROPOSE_RESCHEDULE') && (
              <p>Nếu thợ cần quay lại, hãy chọn đổi lịch để thống nhất giờ sửa lại.</p>
            )}
            <dl className="grid gap-3 rounded-2xl border bg-background p-4 text-sm sm:grid-cols-3">
              <Fact icon={CalendarClock} label="Ngày hẹn">
                {formatCalendarDate(booking.appointment.date)}
              </Fact>
              <Fact icon={Clock} label="Khung giờ">
                {timeRange(booking.appointment)}
              </Fact>
              <Fact icon={History} label="Thời lượng dự kiến">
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

            {pendingAdjustment && (
              <PendingAdjustment adjustment={pendingAdjustment} title="Thợ đề xuất điều chỉnh giá">
                {pendingAdjustment.hasEvidence && (
                  <div className="w-full max-w-sm">
                    <PrivatePhoto
                      photo={pendingAdjustment}
                      alt="Ảnh hiện trạng thợ gửi"
                      source={{
                        queryKey: (aid) => ['bookings', 'evidence', id, aid],
                        load: (aid) => customerBookingsApi.evidence(id, aid),
                      }}
                    />
                  </div>
                )}
                <p className="text-sm">
                  Bạn có thể từ chối để giữ giá cũ hoặc mở khiếu nại nếu chi phí bất thường. Nếu thợ
                  dừng vì bạn từ chối giá mới, bạn không phải trả phí kiểm tra.
                </p>
                {can('RESPOND_ADJUSTMENT') && (
                  <>
                    <Button
                      onClick={() => open({ kind: 'approveAdjustment', id: pendingAdjustment.id })}
                    >
                      <CheckCircle2 aria-hidden="true" /> Đồng ý giá mới
                    </Button>
                    <Button
                      variant="outline"
                      onClick={() => open({ kind: 'rejectAdjustment', id: pendingAdjustment.id })}
                    >
                      Từ chối
                    </Button>
                  </>
                )}
              </PendingAdjustment>
            )}

            {pendingReschedule && (
              <PendingReschedule
                reschedule={pendingReschedule}
                title={
                  pendingReschedule.proposedBy === 'WORKER'
                    ? 'Thợ đề xuất đổi lịch hẹn'
                    : 'Bạn đã đề xuất đổi lịch, đang chờ thợ phản hồi'
                }
              >
                {pendingReschedule.proposedBy === 'WORKER' && can('RESPOND_RESCHEDULE') && (
                  <>
                    <Button
                      onClick={() => open({ kind: 'acceptReschedule', id: pendingReschedule.id })}
                    >
                      <CheckCircle2 aria-hidden="true" /> Đồng ý lịch mới
                    </Button>
                    <Button
                      variant="outline"
                      onClick={() => open({ kind: 'rejectReschedule', id: pendingReschedule.id })}
                    >
                      Giữ lịch cũ
                    </Button>
                  </>
                )}
                {pendingReschedule.proposedBy === 'CUSTOMER' && can('WITHDRAW_RESCHEDULE') && (
                  <Button
                    variant="outline"
                    onClick={() => open({ kind: 'withdrawReschedule', id: pendingReschedule.id })}
                  >
                    Rút đề xuất
                  </Button>
                )}
              </PendingReschedule>
            )}

            {can('CONFIRM_COMPLETION') && latestReport && (
              <Alert variant="info">
                <CheckCircle2 aria-hidden="true" />
                <div className="grid gap-3">
                  <p>
                    Thợ đã gửi kết quả sửa chữa với tổng chi phí{' '}
                    <strong>{formatMoney(latestReport.total)}</strong>. Kiểm tra kết quả bên dưới
                    rồi xác nhận, hoặc báo nếu còn vấn đề chưa được xử lý.
                  </p>
                  <div className="flex flex-wrap gap-2">
                    <Button onClick={() => open({ kind: 'confirmCompletion' })}>
                      <CheckCircle2 aria-hidden="true" /> Xác nhận hoàn thành
                    </Button>
                    {can('REPORT_ISSUE') && (
                      <Button variant="outline" onClick={() => open({ kind: 'reportIssue' })}>
                        Báo còn vấn đề
                      </Button>
                    )}
                  </div>
                </div>
              </Alert>
            )}

            <BookingProgress status={booking.status} milestones={booking.milestones} />
          </CardContent>
        </Card>

        {booking.reports.length > 0 && (
          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Kết quả sửa chữa
              </CardTitle>
            </CardHeader>
            <CardContent className="grid gap-4">
              {[...booking.reports].reverse().map((report, index) => (
                <CompletionReportCard
                  key={report.id}
                  report={report}
                  latest={index === 0}
                  photos={{
                    queryKey: (photoId) => bookingKeys.customerPhoto(id, photoId),
                    load: (photoId) => customerBookingsApi.photo(id, photoId),
                  }}
                />
              ))}
            </CardContent>
          </Card>
        )}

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
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Thợ thực hiện
            </CardTitle>
          </CardHeader>
          <CardContent className="grid gap-4">
            <div className="flex items-center gap-3">
              <WorkerPhoto
                avatar
                className="size-12"
                alt={`Ảnh hồ sơ của ${worker.displayName}`}
                queryKey={['public-worker-profile', String(worker.profileId), 'photo']}
                load={
                  worker.hasProfilePhoto
                    ? () => workerProfileApi.publicPhoto(String(worker.profileId))
                    : undefined
                }
              />
              <div className="grid min-w-0 gap-0.5">
                <p className="font-bold wrap-anywhere">{worker.displayName}</p>
                {worker.publicProfile && <WorkerRating id={worker.profileId} />}
                <p className="text-sm text-muted-foreground">
                  {worker.verified ? 'Đã xác minh' : 'Chưa xác minh'}
                  {worker.yearsOfExperience !== null &&
                    ` · ${worker.yearsOfExperience} năm kinh nghiệm`}
                </p>
              </div>
            </div>
            {booking.status === 'CANCELLED' ? (
              <p className="text-sm text-muted-foreground">
                Thông tin liên hệ không còn hiển thị sau khi lịch hẹn bị hủy.
              </p>
            ) : (
              <a
                href={`tel:${booking.worker.phoneNumber}`}
                className="flex min-h-10 items-center gap-2 rounded-xl border px-3 font-semibold outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40"
              >
                <Phone className="size-4" aria-hidden="true" />
                Gọi thợ: {booking.worker.phoneNumber}
              </a>
            )}
            {worker.publicProfile && (
              <Link
                to={`/workers/${worker.profileId}`}
                className="text-sm font-semibold text-primary underline-offset-4 outline-none hover:underline focus-visible:ring-[3px] focus-visible:ring-ring/40"
              >
                Xem hồ sơ thợ
              </Link>
            )}
          </CardContent>
        </Card>

        {(booking.paymentStatus === 'PENDING' || booking.paymentStatus === 'PAID') && (
          <InvoicePanel bookingId={booking.id} side="customer" />
        )}

        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Chi phí
            </CardTitle>
          </CardHeader>
          <CardContent>
            <PriceSummary
              price={booking.price}
              quotation={booking.quotation}
              adjustments={booking.adjustments}
              settlement={booking.settlement}
            />
          </CardContent>
        </Card>

        {otherActions.length > 0 && (
          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Thao tác khác
              </CardTitle>
            </CardHeader>
            <CardContent className="grid gap-2">
              {otherActions.map(({ label, icon: Icon, dialog: next, danger }) => (
                <Button
                  key={label}
                  variant="outline"
                  className={danger ? 'justify-start text-destructive' : 'justify-start'}
                  onClick={() => open(next)}
                >
                  <Icon aria-hidden="true" /> {label}
                </Button>
              ))}
            </CardContent>
          </Card>
        )}
      </div>

      {dialog?.kind === 'confirmCompletion' && latestReport && (
        <ConfirmDialog
          title="Xác nhận hoàn thành?"
          detail={`Bạn xác nhận công việc đã hoàn thành. Số tiền thanh toán cuối cùng là ${formatMoney(
            latestReport.total,
          )} và sẽ không thay đổi nữa.`}
          action="Xác nhận hoàn thành"
          actionVariant="default"
          pendingLabel="Đang xác nhận…"
          cancelLabel="Xem lại"
          onCancel={shared.onClose}
          pending={shared.pending}
          error={shared.error}
          onConfirm={() =>
            run(
              () => customerBookingsApi.confirmCompletion(id),
              'Đã xác nhận hoàn thành. Dịch vụ đang chờ thanh toán.',
            )
          }
        />
      )}
      {dialog?.kind === 'reportIssue' && (
        <ReasonDialog
          {...shared}
          title="Báo còn vấn đề chưa xử lý"
          detail="Thợ sẽ tiếp tục xử lý và gửi lại kết quả. Mô tả rõ vấn đề bạn còn gặp."
          action="Gửi cho thợ"
          actionVariant="default"
          label="Vấn đề còn lại"
          placeholder="Ví dụ: Vòi nước vẫn còn rỉ ở chân ren"
          onSubmit={(reason) =>
            run(
              () => customerBookingsApi.reportIssue(id, reason ?? ''),
              'Đã gửi vấn đề cho thợ. Thợ sẽ tiếp tục xử lý.',
            )
          }
        />
      )}
      {dialog?.kind === 'approveAdjustment' && pendingAdjustment && (
        <ConfirmDialog
          title="Đồng ý giá mới?"
          detail={`Giá dịch vụ sẽ đổi từ ${formatMoney(pendingAdjustment.previousTotal)} thành ${formatMoney(
            pendingAdjustment.total,
          )}. Thợ chỉ được làm thêm phần việc theo giá đã được bạn đồng ý.`}
          action="Đồng ý giá mới"
          actionVariant="default"
          pendingLabel="Đang xác nhận…"
          cancelLabel="Xem lại"
          onCancel={shared.onClose}
          pending={shared.pending}
          error={shared.error}
          onConfirm={() =>
            run(() => customerBookingsApi.approveAdjustment(id, dialog.id), 'Đã đồng ý giá mới.')
          }
        />
      )}
      {dialog?.kind === 'rejectAdjustment' && (
        <ReasonDialog
          {...shared}
          required={false}
          title="Từ chối giá mới?"
          detail="Giá đã thống nhất trước đó được giữ nguyên. Thợ có thể tiếp tục theo giá cũ, đề xuất lại hoặc dừng dịch vụ mà không thu phí kiểm tra."
          action="Từ chối"
          label="Ghi chú cho thợ"
          onSubmit={(note) =>
            run(
              () => customerBookingsApi.rejectAdjustment(id, dialog.id, note),
              'Đã từ chối đề xuất điều chỉnh giá.',
            )
          }
        />
      )}
      {dialog?.kind === 'acceptReschedule' && pendingReschedule && (
        <ConfirmDialog
          title="Đồng ý lịch hẹn mới?"
          detail={`Lịch hẹn sẽ đổi sang ${timeRange({
            time: pendingReschedule.proposedTime,
            durationMinutes: pendingReschedule.durationMinutes,
          })}, ${formatCalendarDate(pendingReschedule.proposedDate)}.`}
          action="Đồng ý lịch mới"
          actionVariant="default"
          pendingLabel="Đang xác nhận…"
          cancelLabel="Xem lại"
          onCancel={shared.onClose}
          pending={shared.pending}
          error={shared.error}
          onConfirm={() =>
            run(() => customerBookingsApi.acceptReschedule(id, dialog.id), 'Đã đổi lịch hẹn.')
          }
        />
      )}
      {dialog?.kind === 'rejectReschedule' && (
        <ReasonDialog
          {...shared}
          required={false}
          title="Giữ lịch hẹn cũ?"
          detail="Đề xuất đổi lịch của thợ sẽ bị từ chối; lịch hẹn hiện tại được giữ nguyên."
          action="Giữ lịch cũ"
          actionVariant="default"
          label="Ghi chú cho thợ"
          onSubmit={(note) =>
            run(
              () => customerBookingsApi.rejectReschedule(id, dialog.id, note),
              'Đã giữ lịch hẹn cũ.',
            )
          }
        />
      )}
      {dialog?.kind === 'withdrawReschedule' && (
        <ConfirmDialog
          title="Rút đề xuất đổi lịch?"
          detail="Lịch hẹn hiện tại được giữ nguyên."
          action="Rút đề xuất"
          actionVariant="default"
          pendingLabel="Đang rút…"
          cancelLabel="Quay lại"
          onCancel={shared.onClose}
          pending={shared.pending}
          error={shared.error}
          onConfirm={() =>
            run(
              () => customerBookingsApi.withdrawReschedule(id, dialog.id),
              'Đã rút đề xuất đổi lịch.',
            )
          }
        />
      )}
      {dialog?.kind === 'reschedule' && (
        <RescheduleDialog
          {...shared}
          appointment={booking.appointment}
          counterpart="thợ"
          onSubmit={(payload) =>
            run(
              () => customerBookingsApi.proposeReschedule(id, payload),
              'Đã gửi đề xuất đổi lịch. Lịch chỉ thay đổi khi thợ đồng ý.',
            )
          }
        />
      )}
      {dialog?.kind === 'cancel' && (
        <ReasonDialog
          {...shared}
          title="Hủy lịch hẹn?"
          detail="Lịch hẹn và yêu cầu sẽ chuyển sang Đã hủy. Lịch sử vẫn được giữ lại. Không phát sinh phí."
          action="Hủy lịch hẹn"
          pendingLabel="Đang hủy…"
          quickReasons={[
            'Tôi đã tự sửa được',
            'Không còn nhu cầu sửa chữa',
            'Lịch hẹn không còn phù hợp',
          ]}
          onSubmit={(reason) =>
            run(() => customerBookingsApi.cancel(id, reason ?? ''), 'Đã hủy lịch hẹn.')
          }
        />
      )}
      {dialog?.kind === 'noShow' && (
        <ReasonDialog
          {...shared}
          title="Báo thợ không đến?"
          detail="Lịch hẹn sẽ bị hủy và bạn có thể mở lại yêu cầu để nhận báo giá từ thợ khác."
          action="Báo thợ không đến"
          quickReasons={['Thợ không đến và không liên lạc được', 'Thợ báo đến nhưng không đến']}
          onSubmit={(reason) =>
            run(
              () => customerBookingsApi.reportNoShow(id, reason ?? ''),
              'Đã ghi nhận thợ không đến. Bạn có thể mở lại yêu cầu để nhận báo giá mới.',
            )
          }
        />
      )}
      {dialog?.kind === 'decline' && (
        <ReasonDialog
          {...shared}
          title="Không sửa nữa?"
          detail={
            booking.price.inspectionFee
              ? `Dịch vụ sẽ dừng. Vì thợ đã đến kiểm tra, phí kiểm tra đã thỏa thuận ${formatMoney(
                  booking.price.inspectionFee,
                )} sẽ phải thanh toán.`
              : 'Dịch vụ sẽ dừng. Báo giá không có phí kiểm tra nên không phát sinh chi phí.'
          }
          action="Dừng dịch vụ"
          pendingLabel="Đang dừng…"
          onSubmit={(reason) =>
            run(() => customerBookingsApi.decline(id, reason ?? ''), 'Đã dừng dịch vụ.')
          }
        />
      )}
      {dialog?.kind === 'dispute' && (
        <ReasonDialog
          {...shared}
          title="Mở khiếu nại?"
          detail="Mọi thao tác trên lịch hẹn sẽ tạm dừng để Homivo xem xét. Homivo không tự động giải quyết hay tính phí."
          action="Mở khiếu nại"
          label="Nội dung khiếu nại"
          onSubmit={(reason) =>
            run(() => customerBookingsApi.dispute(id, reason ?? ''), 'Đã gửi khiếu nại.')
          }
        />
      )}
    </div>
  );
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
