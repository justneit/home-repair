import { Link } from 'react-router';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { adminFiles, type BookingDetail, type HistoryEntry } from '@/features/admin/api';
import {
  Facts,
  LinkButton,
  PrivateImage,
  StatusBadge,
} from '@/features/admin/components/AdminBits';
import {
  DISPUTE_CATEGORY,
  DISPUTE_STATUS,
  label,
  ROLE_LABEL,
  toneOf,
} from '@/features/admin/labels';
import {
  ADJUSTMENT_STATUS_LABEL,
  BOOKING_ACTION_LABEL,
  BOOKING_STATUS_LABEL,
  CLOSURE_REASON_LABEL,
  PAYMENT_STATUS_LABEL,
  RESCHEDULE_STATUS_LABEL,
} from '@/features/bookings/lib/labels';
import type {
  AdjustmentStatus,
  BookingAction,
  BookingStatus,
  ClosureReason,
  PaymentStatus,
  RescheduleStatus,
} from '@/features/bookings/types';
import { money } from '@/features/finance/labels';
import { formatDateTime } from '@/features/service-requests/lib/labels';

export function Timeline({
  entries,
  actionLabel,
}: {
  entries: HistoryEntry[];
  actionLabel?: (action: string) => string;
}) {
  if (entries.length === 0)
    return <p className="text-sm text-muted-foreground">Chưa có sự kiện.</p>;
  return (
    <ol className="grid gap-3 border-l pl-4 text-sm">
      {entries.map((entry, index) => (
        <li key={`${entry.at}-${index}`} className="grid gap-0.5">
          <span className="font-medium">
            {actionLabel ? actionLabel(entry.action) : entry.action}
          </span>
          <span className="text-xs text-muted-foreground">
            {formatDateTime(entry.at)} · {entry.actor ?? ROLE_LABEL[entry.role ?? ''] ?? 'Hệ thống'}
            {entry.role ? ` (${ROLE_LABEL[entry.role] ?? entry.role})` : ''}
          </span>
          {entry.note && <span className="text-muted-foreground">“{entry.note}”</span>}
        </li>
      ))}
    </ol>
  );
}

/** Everything about one booking, read-only (also used inside a dispute case). */
export function BookingOverview({ detail }: { detail: BookingDetail }) {
  const b = detail.booking;
  const payment = detail.payment?.payment;
  return (
    <div className="grid gap-6">
      <div className="grid gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Lịch dịch vụ #{b.id}
            </CardTitle>
          </CardHeader>
          <CardContent className="grid gap-4">
            <Facts
              items={[
                [
                  'Yêu cầu',
                  <Link
                    key="r"
                    to={`/admin/service-requests/${b.requestId}`}
                    className="text-primary hover:underline"
                  >
                    #{b.requestId} · {b.title}
                  </Link>,
                ],
                ['Danh mục', b.category],
                [
                  'Khách hàng',
                  <Link
                    key="c"
                    to={`/admin/users/${b.customerId}`}
                    className="text-primary hover:underline"
                  >
                    {b.customerName}
                  </Link>,
                ],
                [
                  'Thợ',
                  <Link
                    key="w"
                    to={`/admin/users/${b.workerUserId}`}
                    className="text-primary hover:underline"
                  >
                    {b.workerName}
                  </Link>,
                ],
                ['Trạng thái', BOOKING_STATUS_LABEL[b.status as BookingStatus] ?? b.status],
                [
                  'Thanh toán',
                  PAYMENT_STATUS_LABEL[b.paymentStatus as PaymentStatus] ?? b.paymentStatus,
                ],
                [
                  'Lịch hẹn',
                  `${b.appointmentDate.split('-').reverse().join('/')} ${b.appointmentTime.slice(0, 5)} · ${detail.durationMinutes} phút`,
                ],
                [
                  'Địa chỉ',
                  [detail.streetAddress, detail.wardName, b.provinceName]
                    .filter(Boolean)
                    .join(', '),
                ],
                [
                  'Giá thỏa thuận',
                  `${money(b.agreedTotal)} (công ${money(detail.laborCost)}, vật tư ${money(detail.materialCost)})`,
                ],
                ['Giá quyết toán', b.finalTotal === null ? '—' : money(b.finalTotal)],
                [
                  'Hoa hồng',
                  detail.commissionAmount === null
                    ? `${detail.commissionRateBps / 100}%`
                    : `${money(detail.commissionAmount)} (${detail.commissionRateBps / 100}%)`,
                ],
                ['Thợ nhận', detail.workerProceeds === null ? '—' : money(detail.workerProceeds)],
                [
                  'Kết thúc',
                  b.closureReason
                    ? `${CLOSURE_REASON_LABEL[b.closureReason as ClosureReason] ?? b.closureReason}${detail.closedByRole ? ` · ${ROLE_LABEL[detail.closedByRole] ?? detail.closedByRole}` : ''}${b.closedAt ? ` · ${formatDateTime(b.closedAt)}` : ''}`
                    : '—',
                ],
                ['Ghi chú kết thúc', detail.closureNote],
              ]}
            />
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Thanh toán, hoàn tiền và đánh giá
            </CardTitle>
          </CardHeader>
          <CardContent className="grid gap-4">
            {payment ? (
              <>
                <Facts
                  items={[
                    ['Hóa đơn', `#${payment.invoiceId} · ${payment.status}`],
                    ['Phương thức', payment.paymentMethod ?? '—'],
                    ['Tổng tiền', money(payment.totalAmount)],
                    ['Hoa hồng', money(payment.commissionAmount)],
                    ['Đã thanh toán', money(payment.paidAmount)],
                    ['Đã hoàn', money(payment.refundedAmount)],
                    ['Thanh toán lúc', payment.paidAt ? formatDateTime(payment.paidAt) : '—'],
                    [
                      'Tranh chấp thanh toán',
                      detail.payment?.disputes
                        .map((d) => `#${d.id} ${d.status}${d.outcome ? ` (${d.outcome})` : ''}`)
                        .join(', ') || 'Không',
                    ],
                  ]}
                />
                <LinkButton to={`/admin/finance/payments/${payment.invoiceId}`}>
                  Chi tiết thanh toán và sổ cái
                </LinkButton>
              </>
            ) : (
              <p className="text-sm text-muted-foreground">Chưa phát hành hóa đơn.</p>
            )}
            <div className="grid gap-1 border-t pt-3 text-sm">
              <p className="font-semibold">Đánh giá</p>
              {detail.review ? (
                <p>
                  {detail.review.rating}★ · {detail.review.feedback}
                  {detail.review.hidden && (
                    <span className="text-muted-foreground"> (đang ẩn)</span>
                  )}
                </p>
              ) : (
                <p className="text-muted-foreground">Chưa có đánh giá.</p>
              )}
            </div>
            <div className="grid gap-2 border-t pt-3 text-sm">
              <p className="font-semibold">Khiếu nại</p>
              {detail.cases.length === 0 ? (
                <p className="text-muted-foreground">Không có khiếu nại.</p>
              ) : (
                <ul className="grid gap-1.5">
                  {detail.cases.map((item) => (
                    <li key={item.id} className="flex flex-wrap items-center gap-2">
                      <Link
                        to={`/admin/disputes/${item.id}`}
                        className="text-primary hover:underline"
                      >
                        #{item.id} · {DISPUTE_CATEGORY[item.category] ?? item.category}
                      </Link>
                      <StatusBadge
                        label={label(DISPUTE_STATUS, item.status)}
                        tone={toneOf(DISPUTE_STATUS, item.status)}
                      />
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </CardContent>
        </Card>
      </div>

      {detail.quotation && (
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Báo giá được chọn
            </CardTitle>
          </CardHeader>
          <CardContent className="grid gap-2 text-sm">
            <p>
              Công {money(detail.quotation.laborCost)} · vật tư{' '}
              {money(detail.quotation.materialCost)}
              {detail.quotation.inspectionFee
                ? ` · phí kiểm tra ${money(detail.quotation.inspectionFee)}`
                : ''}{' '}
              · tổng {money(detail.quotation.estimatedTotal)}
            </p>
            <p className="text-muted-foreground">{detail.quotation.approach}</p>
          </CardContent>
        </Card>
      )}

      {(detail.adjustments.length > 0 || detail.reschedules.length > 0) && (
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Điều chỉnh giá và đổi lịch
            </CardTitle>
          </CardHeader>
          <CardContent className="grid gap-3 text-sm">
            {detail.adjustments.map((item) => (
              <p key={`a${item.id}`}>
                Điều chỉnh #{item.number}: {money(item.previousTotal)} → {money(item.total)} ·{' '}
                {ADJUSTMENT_STATUS_LABEL[item.status as AdjustmentStatus] ?? item.status} · “
                {item.reason}”
              </p>
            ))}
            {detail.reschedules.map((item) => (
              <p key={`r${item.id}`}>
                Đổi lịch ({ROLE_LABEL[item.proposedByRole] ?? item.proposedByRole}):{' '}
                {item.previousDate} {item.previousTime.slice(0, 5)} → {item.proposedDate}{' '}
                {item.proposedTime.slice(0, 5)} ·{' '}
                {RESCHEDULE_STATUS_LABEL[item.status as RescheduleStatus] ?? item.status}
              </p>
            ))}
          </CardContent>
        </Card>
      )}

      {detail.reports.length > 0 && (
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Báo cáo hoàn thành
            </CardTitle>
          </CardHeader>
          <CardContent className="grid gap-4 text-sm">
            {detail.reports.map((report) => (
              <div key={report.id} className="grid gap-2 rounded-xl border p-3">
                <p className="font-medium">
                  {formatDateTime(report.submittedAt)} · {report.status} · {money(report.total)}
                </p>
                <p>{report.workSummary}</p>
                {report.customerFeedback && (
                  <p className="text-muted-foreground">Khách hàng: “{report.customerFeedback}”</p>
                )}
                <ul className="flex flex-wrap gap-3">
                  {report.photos.map((photo) => (
                    <li key={photo.id} className="grid gap-1">
                      <span className="text-xs text-muted-foreground">
                        {photo.phase === 'BEFORE' ? 'Trước' : 'Sau'}
                      </span>
                      <PrivateImage
                        url={adminFiles.completionPhoto(photo.id)}
                        alt={`Ảnh ${photo.phase === 'BEFORE' ? 'trước' : 'sau'} khi sửa`}
                      />
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </CardContent>
        </Card>
      )}

      <Card>
        <CardHeader>
          <CardTitle as="h2" className="text-lg">
            Dòng thời gian
          </CardTitle>
        </CardHeader>
        <CardContent>
          <Timeline
            entries={detail.timeline}
            actionLabel={(action) => BOOKING_ACTION_LABEL[action as BookingAction] ?? action}
          />
        </CardContent>
      </Card>
    </div>
  );
}
