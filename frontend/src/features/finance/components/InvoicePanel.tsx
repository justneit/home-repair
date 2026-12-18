import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Banknote,
  CheckCircle2,
  CreditCard,
  Info,
  Receipt,
  RefreshCw,
  ShieldAlert,
} from 'lucide-react';
import { useState } from 'react';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { getApiError } from '@/features/auth/lib/error-messages';
import { bookingKeys } from '@/features/bookings/api/bookings-api';
import { customerPaymentsApi, financeKeys, workerFinanceApi } from '@/features/finance/api';
import {
  AmountForm,
  ErrorText,
  MoneyLine,
  ProviderBadge,
  ReasonForm,
  StatusBadge,
} from '@/features/finance/components/FinanceBits';
import {
  ATTEMPT_STATUS,
  CASH_STATUS,
  INVOICE_STATUS,
  METHOD_LABEL,
  money,
  percent,
  REFUND_STATUS,
} from '@/features/finance/labels';
import type { Invoice } from '@/features/finance/types';
import { serviceRequestKeys } from '@/features/service-requests/api/service-requests-api';
import { formatDateTime } from '@/features/service-requests/lib/labels';

type Side = 'customer' | 'worker';
type Form = 'cash' | 'dispute' | null;

/**
 * The final invoice of a booking: amount breakdown, payment by VNPay or cash, receipt, refunds
 * and disputes. The customer never sees the commission; the worker sees their share.
 */
export function InvoicePanel({ bookingId, side }: { bookingId: number; side: Side }) {
  const client = useQueryClient();
  const [form, setForm] = useState<Form>(null);
  const [message, setMessage] = useState('');
  const api = side === 'customer' ? customerPaymentsApi : workerFinanceApi;
  const key =
    side === 'customer'
      ? financeKeys.customerInvoice(bookingId)
      : financeKeys.workerInvoice(bookingId);
  const invoice = useQuery({ queryKey: key, queryFn: () => api.invoice(bookingId), retry: false });

  const refresh = () =>
    Promise.all([
      client.invalidateQueries({ queryKey: financeKeys.all }),
      client.invalidateQueries({ queryKey: bookingKeys.all }),
      client.invalidateQueries({ queryKey: serviceRequestKeys.all }),
    ]);
  const action = useMutation({
    mutationFn: (run: () => Promise<unknown>) => run(),
    onSuccess: refresh,
    async onError(error) {
      if (getApiError(error)?.status === 409) await refresh();
    },
  });
  const pay = useMutation({
    mutationFn: () => customerPaymentsApi.payOnline(bookingId),
    onSuccess: (started) => window.location.assign(started.paymentUrl),
    async onError(error) {
      if (getApiError(error)?.status === 409) await refresh();
    },
  });

  function run(call: () => Promise<unknown>, done: string) {
    setMessage('');
    action.mutate(call, {
      onSuccess() {
        setForm(null);
        setMessage(done);
      },
    });
  }

  if (invoice.isPending) {
    return (
      <Card>
        <CardContent>
          <p role="status" className="text-sm text-muted-foreground">
            Đang tải hóa đơn…
          </p>
        </CardContent>
      </Card>
    );
  }
  if (invoice.isError || !invoice.data) {
    return getApiError(invoice.error)?.status === 404 ? null : (
      <Alert variant="destructive">
        <Info aria-hidden="true" />
        <p>Không thể tải thông tin thanh toán.</p>
      </Alert>
    );
  }

  const data: Invoice = invoice.data;
  const can = (name: Invoice['actions'][number]) => data.actions.includes(name);
  const status = INVOICE_STATUS[data.status];
  const pendingAttempt = data.attempts.find((attempt) => attempt.status === 'PENDING');
  const myCashAmount = side === 'customer' ? data.cash?.customerAmount : data.cash?.workerAmount;
  const busy = action.isPending || pay.isPending;

  return (
    <Card aria-labelledby={`invoice-${data.id}`}>
      <CardHeader className="gap-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <CardTitle as="h2" id={`invoice-${data.id}`} className="flex items-center gap-2 text-lg">
            <Receipt className="size-5" aria-hidden="true" />
            Thanh toán
          </CardTitle>
          <div className="flex flex-wrap gap-2">
            <StatusBadge label={status.label} tone={status.tone} />
            {(data.paymentMethod === 'VNPAY' || can('PAY_ONLINE') || pendingAttempt) && (
              <ProviderBadge mode={data.providerMode} />
            )}
          </div>
        </div>
      </CardHeader>
      <CardContent className="grid gap-4 text-sm">
        <dl className="grid gap-2">
          {data.laborAmount > 0 && <MoneyLine label="Tiền công" value={data.laborAmount} />}
          {data.materialAmount > 0 && <MoneyLine label="Vật tư" value={data.materialAmount} />}
          {data.inspectionFeeAmount > 0 && (
            <MoneyLine label="Phí kiểm tra" value={data.inspectionFeeAmount} />
          )}
          {data.discountAmount > 0 && <MoneyLine label="Giảm giá" value={-data.discountAmount} />}
          <MoneyLine label="Tổng thanh toán" value={data.totalAmount} strong />
          {data.refundedAmount > 0 && (
            <MoneyLine label="Đã hoàn lại" value={-data.refundedAmount} />
          )}
        </dl>

        {side === 'worker' && data.earnings && (
          <dl className="grid gap-2 rounded-xl border bg-background p-3">
            <MoneyLine
              label={`Phí nền tảng (${percent(data.earnings.commissionRate)})`}
              hint={`Tính trên ${money(data.earnings.commissionableAmount)} tiền công và phí kiểm tra, không tính vật tư`}
              value={-data.earnings.commissionAmount}
            />
            {data.earnings.commissionReversed > 0 && (
              <MoneyLine
                label="Phí được hoàn do hoàn tiền"
                value={data.earnings.commissionReversed}
              />
            )}
            <MoneyLine label="Bạn nhận" value={data.earnings.workerShare} strong />
            {data.earnings.settleAfter && data.earnings.earningStatus !== 'SETTLED' && (
              <p className="text-xs text-muted-foreground">
                {data.earnings.earningStatus === 'HELD'
                  ? 'Đang tạm giữ do tranh chấp.'
                  : `Chuyển vào số dư khả dụng sau ${formatDateTime(data.earnings.settleAfter)}.`}
              </p>
            )}
            {data.paymentMethod === 'CASH' && data.status === 'PAID' && (
              <p className="text-xs text-muted-foreground">
                Khách trả tiền mặt trực tiếp cho bạn; phí nền tảng được trừ từ ký quỹ, số dư khả
                dụng hoặc ghi nhận công nợ.
              </p>
            )}
          </dl>
        )}

        {data.status === 'PAID' && (
          <Alert variant="success">
            <CheckCircle2 aria-hidden="true" />
            <div className="grid gap-0.5">
              <p className="font-semibold">
                Đã thanh toán {data.paymentMethod ? `bằng ${METHOD_LABEL[data.paymentMethod]}` : ''}
              </p>
              {data.receiptNumber && <p>Biên nhận: {data.receiptNumber}</p>}
              {data.paidAt && <p>{formatDateTime(data.paidAt)}</p>}
            </div>
          </Alert>
        )}

        {data.status === 'PENDING_ONLINE' && (
          <Alert variant="info">
            <Info aria-hidden="true" />
            <p>
              Đang chờ kết quả từ VNPay. Thanh toán chỉ được ghi nhận khi Homivo nhận xác nhận từ
              VNPay, không dựa vào trang chuyển hướng.
            </p>
          </Alert>
        )}

        {data.cash && (data.status === 'PENDING_CASH' || data.cash.status === 'MISMATCH') && (
          <div className="grid gap-1 rounded-xl border p-3">
            <p className="flex items-center gap-2 font-semibold">
              <Banknote className="size-4" aria-hidden="true" />
              Tiền mặt: {CASH_STATUS[data.cash.status] ?? data.cash.status}
            </p>
            <p className="text-muted-foreground">
              Khách xác nhận:{' '}
              {data.cash.customerAmount !== null ? money(data.cash.customerAmount) : 'chưa'} · Thợ
              xác nhận: {data.cash.workerAmount !== null ? money(data.cash.workerAmount) : 'chưa'}
            </p>
            {data.cash.status === 'MISMATCH' && (
              <p className="text-warning-strong">
                Số tiền hai bên xác nhận chưa khớp với hóa đơn. Quản trị viên sẽ liên hệ để xử lý.
              </p>
            )}
          </div>
        )}

        {data.dispute && data.dispute.status === 'OPEN' && (
          <Alert variant="warning">
            <ShieldAlert aria-hidden="true" />
            <div className="grid gap-0.5">
              <p className="font-semibold">Đang có tranh chấp thanh toán</p>
              <p className="wrap-anywhere">{data.dispute.reason}</p>
              {data.dispute.heldAmount > 0 && side === 'worker' && (
                <p>Tạm giữ {money(data.dispute.heldAmount)} cho đến khi được xử lý.</p>
              )}
            </div>
          </Alert>
        )}
        {data.dispute && data.dispute.status === 'RESOLVED' && data.dispute.resolutionNote && (
          <p className="rounded-xl border p-3 text-muted-foreground">
            Kết quả xử lý tranh chấp: {data.dispute.resolutionNote}
          </p>
        )}

        {message && (
          <p role="status" className="font-medium text-success-strong">
            {message}
          </p>
        )}
        <ErrorText error={form ? null : (action.error ?? pay.error)} />

        <div className="flex flex-wrap gap-2">
          {side === 'customer' && can('PAY_ONLINE') && (
            <Button disabled={busy} onClick={() => pay.mutate()}>
              <CreditCard aria-hidden="true" />
              {pay.isPending ? 'Đang mở VNPay…' : 'Thanh toán qua VNPay'}
            </Button>
          )}
          {side === 'customer' && can('RESUME_ONLINE') && pendingAttempt?.paymentUrl && (
            <Button
              variant="outline"
              onClick={() => window.location.assign(pendingAttempt.paymentUrl!)}
            >
              Tiếp tục thanh toán VNPay
            </Button>
          )}
          {side === 'customer' && can('CHECK_ONLINE') && (
            <Button
              variant="outline"
              disabled={busy}
              onClick={() =>
                run(() => customerPaymentsApi.check(bookingId), 'Đã cập nhật trạng thái.')
              }
            >
              <RefreshCw aria-hidden="true" />
              Kiểm tra kết quả
            </Button>
          )}
          {side === 'customer' && can('CHOOSE_CASH') && (
            <Button
              variant="outline"
              disabled={busy}
              onClick={() =>
                run(
                  () => customerPaymentsApi.chooseCash(bookingId),
                  'Đã chọn tiền mặt. Hãy xác nhận số tiền sau khi trả cho thợ.',
                )
              }
            >
              <Banknote aria-hidden="true" />
              Trả tiền mặt
            </Button>
          )}
          {can('CONFIRM_CASH') && form !== 'cash' && (
            <Button
              variant={myCashAmount != null ? 'outline' : 'default'}
              disabled={busy}
              onClick={() => setForm('cash')}
            >
              {side === 'customer' ? 'Xác nhận đã trả tiền mặt' : 'Xác nhận đã nhận tiền mặt'}
            </Button>
          )}
          {side === 'customer' && can('CANCEL_CASH') && (
            <Button
              variant="ghost"
              disabled={busy}
              onClick={() =>
                run(() => customerPaymentsApi.cancelCash(bookingId), 'Đã hủy chọn tiền mặt.')
              }
            >
              Đổi phương thức
            </Button>
          )}
          {can('OPEN_DISPUTE') && form !== 'dispute' && (
            <Button variant="ghost" disabled={busy} onClick={() => setForm('dispute')}>
              <ShieldAlert aria-hidden="true" />
              {data.status === 'PAID' ? 'Khiếu nại sau thanh toán' : 'Không đồng ý hóa đơn'}
            </Button>
          )}
        </div>

        {form === 'cash' && (
          <AmountForm
            label={
              side === 'customer' ? 'Số tiền mặt bạn đã trả cho thợ' : 'Số tiền mặt bạn đã nhận'
            }
            submitLabel="Xác nhận"
            initial={data.totalAmount}
            hint={`Hóa đơn: ${money(data.totalAmount)}. Thanh toán hoàn tất khi hai bên xác nhận cùng số tiền.`}
            pending={action.isPending}
            error={action.error}
            onCancel={() => setForm(null)}
            onSubmit={(amount) =>
              run(() => api.confirmCash(bookingId, amount), 'Đã ghi nhận xác nhận của bạn.')
            }
          />
        )}
        {form === 'dispute' && (
          <ReasonForm
            label="Mô tả vấn đề"
            placeholder="Ví dụ: công việc chưa hoàn thành, số tiền chưa đúng thỏa thuận…"
            submitLabel="Gửi khiếu nại"
            variant="destructive"
            pending={action.isPending}
            error={action.error}
            onCancel={() => setForm(null)}
            onSubmit={(reason) =>
              run(
                () => api.dispute(bookingId, reason),
                'Đã gửi khiếu nại. Quản trị viên sẽ xem xét; chỉ khoản tiền liên quan được tạm giữ.',
              )
            }
          />
        )}

        {data.refunds.length > 0 && (
          <div className="grid gap-2">
            <h3 className="font-semibold">Hoàn tiền</h3>
            <ul className="grid gap-2">
              {data.refunds.map((refund) => {
                const refundStatus = REFUND_STATUS[refund.status];
                const confirmed =
                  side === 'customer' ? refund.customerConfirmedAt : refund.workerConfirmedAt;
                return (
                  <li key={refund.id} className="grid gap-1 rounded-xl border p-3">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="font-semibold tabular-nums">{money(refund.amount)}</span>
                      <StatusBadge label={refundStatus.label} tone={refundStatus.tone} />
                    </div>
                    <p className="text-muted-foreground">
                      {refund.kind === 'EXCESS_PAYMENT'
                        ? 'Hoàn khoản thanh toán thừa'
                        : refund.reason}
                      {' · '}
                      {METHOD_LABEL[refund.method]}
                      {refund.method === 'VNPAY' &&
                        refund.status === 'COMPLETED' &&
                        !refund.providerConfirmed &&
                        ' (mô phỏng)'}
                    </p>
                    {side === 'worker' && refund.commissionReversed > 0 && (
                      <p className="text-muted-foreground">
                        Phí nền tảng được hoàn: {money(refund.commissionReversed)}
                      </p>
                    )}
                    {refund.status === 'AWAITING_CONFIRMATION' &&
                      can('CONFIRM_REFUND') &&
                      !confirmed && (
                        <Button
                          size="sm"
                          className="justify-self-start"
                          disabled={busy}
                          onClick={() =>
                            run(
                              () => api.confirmRefund(bookingId, refund.id),
                              'Đã xác nhận hoàn tiền.',
                            )
                          }
                        >
                          {side === 'customer' ? 'Tôi đã nhận lại tiền' : 'Tôi đã trả lại tiền'}
                        </Button>
                      )}
                  </li>
                );
              })}
            </ul>
          </div>
        )}

        {data.attempts.length > 0 && (
          <details className="rounded-xl border p-3">
            <summary className="cursor-pointer rounded-lg font-semibold outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40">
              Lịch sử giao dịch VNPay ({data.attempts.length})
            </summary>
            <ul className="mt-2 grid gap-1.5">
              {data.attempts.map((attempt) => (
                <li key={attempt.txnRef} className="flex flex-wrap justify-between gap-2">
                  <span className="font-mono text-xs">{attempt.txnRef}</span>
                  <span>
                    {ATTEMPT_STATUS[attempt.status] ?? attempt.status} ·{' '}
                    {formatDateTime(attempt.createdAt)}
                  </span>
                </li>
              ))}
            </ul>
          </details>
        )}
      </CardContent>
    </Card>
  );
}
