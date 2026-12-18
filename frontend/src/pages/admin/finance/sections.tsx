import { useMutation, useQuery } from '@tanstack/react-query';
import { CheckCircle2, ShieldAlert } from 'lucide-react';
import { useId, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { Textarea } from '@/components/ui/textarea';
import { adminFinanceApi, type Policy } from '@/features/finance/admin-api';
import { financeKeys } from '@/features/finance/api';
import {
  DataTable,
  ErrorText,
  ProviderBadge,
  ReasonForm,
  StatusBadge,
} from '@/features/finance/components/FinanceBits';
import {
  ATTEMPT_STATUS,
  BANK_STATUS,
  DEBT_KIND,
  METHOD_LABEL,
  money,
  REFUND_STATUS,
  WITHDRAWAL_STATUS,
} from '@/features/finance/labels';
import type { PaymentDispute, Withdrawal } from '@/features/finance/types';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { Pager } from '@/pages/admin/finance/shared';
import { useAdminRefresh } from '@/pages/admin/finance/use-admin-refresh';

const key = (...parts: unknown[]) => [...financeKeys.admin, ...parts];

function Loading({
  query,
  label,
}: {
  query: { isPending: boolean; isError: boolean };
  label: string;
}) {
  if (query.isPending) return <p role="status">Đang tải {label}…</p>;
  if (query.isError) return <p role="alert">Không thể tải {label}.</p>;
  return null;
}

function StatusFilter({
  value,
  onChange,
  options,
}: {
  value: string;
  onChange: (value: string) => void;
  options: Record<string, { label: string } | string>;
}) {
  const id = useId();
  return (
    <div className="grid max-w-xs gap-1.5">
      <Label htmlFor={id}>Trạng thái</Label>
      <NativeSelect id={id} value={value} onChange={(event) => onChange(event.target.value)}>
        <option value="">Tất cả</option>
        {Object.entries(options).map(([option, label]) => (
          <option key={option} value={option}>
            {typeof label === 'string' ? label : label.label}
          </option>
        ))}
      </NativeSelect>
    </div>
  );
}

// --- overview ------------------------------------------------------------------------------------

export function OverviewSection() {
  const overview = useQuery({ queryKey: key('overview'), queryFn: adminFinanceApi.overview });
  const integrity = useQuery({ queryKey: key('integrity'), queryFn: adminFinanceApi.integrity });
  const data = overview.data;
  const peak = Math.max(1, ...(data?.months.map((month) => month.gross) ?? [1]));
  return (
    <div className="grid gap-6">
      <Loading query={overview} label="tổng quan" />
      {data && (
        <>
          <div className="flex flex-wrap items-center gap-2">
            <ProviderBadge mode={data.providerMode} />
            {data.providerMode === 'MOCK' && (
              <span className="text-sm text-muted-foreground">
                Chưa cấu hình VNPay Sandbox; giao dịch trực tuyến đang dùng cổng mô phỏng.
              </span>
            )}
          </div>
          <section
            aria-label="Doanh thu nền tảng"
            className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4"
          >
            <div className="grid gap-1 rounded-3xl bg-primary p-6 text-primary-foreground sm:col-span-2 lg:row-span-2">
              <p className="text-sm font-semibold opacity-90">Phí nền tảng đã ghi nhận</p>
              <p className="text-4xl font-extrabold tabular-nums">{money(data.commissionEarned)}</p>
              <p className="text-sm opacity-90">
                Đã thu {money(data.commissionCollected)} · Chưa thu (công nợ){' '}
                {money(data.commissionOutstanding)}
              </p>
              <p className="text-sm opacity-90">
                Đã hoàn theo tỷ lệ {money(data.commissionReversed)} · Phí rút tiền{' '}
                {money(data.withdrawalFees)}
              </p>
            </div>
            <Tile label="Thu qua VNPay" value={money(data.paidOnline)} />
            <Tile label="Thu tiền mặt" value={money(data.paidCash)} />
            <Tile
              label="Công nợ thợ"
              value={money(data.outstandingDebt)}
              hint={`Quá hạn ${money(data.overdueDebt)}`}
            />
            <Tile label="Ký quỹ của thợ" value={money(data.workerDeposits)} />
            <Tile label="Thu nhập chờ đối soát" value={money(data.pendingWorkerEarnings)} />
            <Tile label="Số dư khả dụng của thợ" value={money(data.availableWorkerFunds)} />
            <Tile
              label="Nghĩa vụ chi trả (mô phỏng)"
              value={money(data.simulatedPayoutObligations)}
              hint={`Đang rút ${money(data.withdrawalsInProgress)} · tạm khóa ${money(data.lockedWorkerFunds)}`}
            />
            <Tile
              label="Phải hoàn cho khách"
              value={money(data.customerRefundsPayable)}
              hint={`Đã hoàn ${money(data.refundedToCustomers)}`}
            />
          </section>
          <section aria-label="Việc cần xử lý" className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
            <Todo
              to="/admin/finance/payments"
              label="Hóa đơn chưa thanh toán"
              value={data.invoicesUnpaid}
            />
            <Todo
              to="/admin/finance/reconciliation"
              label="Giao dịch VNPay đang chờ"
              value={data.pendingOnline}
            />
            <Todo
              to="/admin/finance/payments?status=PENDING_CASH"
              label="Tiền mặt cần xem xét"
              value={data.cashToReview}
            />
            <Todo
              to="/admin/finance/disputes"
              label="Tranh chấp đang mở"
              value={data.openDisputes}
            />
            <Todo
              to="/admin/finance/refunds"
              label="Hoàn tiền cần xử lý"
              value={data.pendingRefunds}
            />
          </section>
          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Doanh thu theo tháng
              </CardTitle>
            </CardHeader>
            <CardContent>
              {data.months.length === 0 ? (
                <p className="text-sm text-muted-foreground">Chưa có hóa đơn đã thanh toán.</p>
              ) : (
                <ul className="grid gap-3 text-sm">
                  {data.months.map((month) => (
                    <li key={month.month} className="grid gap-1">
                      <div className="flex flex-wrap justify-between gap-2">
                        <span className="font-semibold">
                          Tháng {month.month.split('-').reverse().join('/')}
                        </span>
                        <span className="tabular-nums">
                          {month.payments} hóa đơn · {money(month.gross)} · phí{' '}
                          {money(month.commission)}
                        </span>
                      </div>
                      <div className="h-2 rounded-full bg-secondary" aria-hidden="true">
                        <div
                          className="h-2 rounded-full bg-primary"
                          style={{ width: `${(month.gross / peak) * 100}%` }}
                        />
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </CardContent>
          </Card>
        </>
      )}
      <Card>
        <CardHeader>
          <CardTitle as="h2" className="text-lg">
            Kiểm tra toàn vẹn sổ cái
          </CardTitle>
        </CardHeader>
        <CardContent className="grid gap-3 text-sm">
          <Loading query={integrity} label="kết quả kiểm tra" />
          {integrity.data &&
            (integrity.data.consistent ? (
              <Alert variant="success">
                <CheckCircle2 aria-hidden="true" />
                <p>
                  Sổ cái cân bằng; số dư của {integrity.data.checkedWallets} ví khớp với{' '}
                  {integrity.data.checkedTransactions} bút toán.
                </p>
              </Alert>
            ) : (
              <Alert variant="destructive">
                <ShieldAlert aria-hidden="true" />
                <ul className="list-disc pl-5">
                  {integrity.data.problems.map((problem) => (
                    <li key={problem}>{problem}</li>
                  ))}
                </ul>
              </Alert>
            ))}
          <Button
            variant="outline"
            className="justify-self-start"
            onClick={() => void integrity.refetch()}
          >
            Kiểm tra lại
          </Button>
        </CardContent>
      </Card>
    </div>
  );
}

function Tile({ label, value, hint }: { label: string; value: string; hint?: string }) {
  return (
    <div className="grid content-start gap-1 rounded-3xl border bg-card p-6">
      <p className="text-sm font-semibold text-muted-foreground">{label}</p>
      <p className="text-2xl font-bold tabular-nums">{value}</p>
      {hint && <p className="text-xs text-muted-foreground">{hint}</p>}
    </div>
  );
}

function Todo({ to, label, value }: { to: string; label: string; value: number }) {
  return (
    <Link
      to={to}
      className="grid gap-1 rounded-2xl border bg-card p-4 outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40"
    >
      <span className="text-2xl font-bold tabular-nums">{value}</span>
      <span className="text-sm text-muted-foreground">{label}</span>
    </Link>
  );
}

// --- debts and deposits ----------------------------------------------------------------------------

export function DebtsSection() {
  const [overdue, setOverdue] = useState(false);
  const debts = useQuery({
    queryKey: key('debts', overdue),
    queryFn: () => adminFinanceApi.debts(overdue),
  });
  return (
    <div className="grid gap-4">
      <label className="flex items-center gap-2 text-sm font-semibold">
        <input
          type="checkbox"
          className="size-4 accent-primary"
          checked={overdue}
          onChange={(e) => setOverdue(e.target.checked)}
        />
        Chỉ công nợ quá hạn
      </label>
      <Loading query={debts} label="công nợ" />
      {debts.data && (
        <DataTable
          rows={debts.data}
          rowKey={(row) => row.id}
          empty="Không có công nợ."
          columns={[
            {
              header: 'Thợ',
              cell: (row) => (
                <Link
                  className="font-semibold text-primary hover:underline"
                  to={`/admin/finance/wallets/${row.walletId}`}
                >
                  {row.workerName}
                </Link>
              ),
            },
            { header: 'Loại', cell: (row) => DEBT_KIND[row.kind] ?? row.kind },
            {
              header: 'Hạn',
              cell: (row) => (
                <span>
                  {formatDateTime(row.dueAt)}{' '}
                  {row.overdue && <StatusBadge label="Quá hạn" tone="destructive" />}
                </span>
              ),
            },
            { header: 'Ban đầu', align: 'right', cell: (row) => money(row.originalAmount) },
            { header: 'Còn lại', align: 'right', cell: (row) => money(row.outstandingAmount) },
          ]}
        />
      )}
    </div>
  );
}

export function DepositsSection() {
  const [status, setStatus] = useState('');
  const deposits = useQuery({
    queryKey: key('deposits', status),
    queryFn: () => adminFinanceApi.deposits(status),
  });
  return (
    <div className="grid gap-4">
      <StatusFilter
        value={status}
        onChange={setStatus}
        options={{
          PENDING: 'Đang chờ',
          SUCCEEDED: 'Thành công',
          FAILED: 'Thất bại',
          EXPIRED: 'Hết hạn',
        }}
      />
      <Loading query={deposits} label="giao dịch nạp" />
      {deposits.data && (
        <DataTable
          rows={deposits.data}
          rowKey={(row) => row.id}
          empty="Chưa có giao dịch nạp tiền."
          columns={[
            { header: 'Thợ', cell: (row) => row.workerName },
            { header: 'Trạng thái', cell: (row) => row.status },
            {
              header: 'Mã VNPay',
              cell: (row) => <span className="font-mono text-xs">{row.txnRef ?? '—'}</span>,
            },
            { header: 'Thời gian', cell: (row) => formatDateTime(row.createdAt) },
            { header: 'Số tiền', align: 'right', cell: (row) => money(row.amount) },
            { header: 'Trả công nợ', align: 'right', cell: (row) => money(row.appliedToDebt) },
            { header: 'Vào ký quỹ', align: 'right', cell: (row) => money(row.creditedToDeposit) },
          ]}
        />
      )}
    </div>
  );
}

// --- withdrawals and bank accounts -----------------------------------------------------------------

export function WithdrawalsSection() {
  const refresh = useAdminRefresh();
  const [status, setStatus] = useState('REQUESTED');
  const banks = useQuery({
    queryKey: key('banks'),
    queryFn: () => adminFinanceApi.bankAccounts('PENDING'),
  });
  const withdrawals = useQuery({
    queryKey: key('withdrawals', status),
    queryFn: () => adminFinanceApi.withdrawals(status),
  });
  const [rejecting, setRejecting] = useState<number | null>(null);
  const review = useMutation({
    mutationFn: ({ id, approve, note }: { id: number; approve: boolean; note: string }) =>
      adminFinanceApi.reviewBank(id, approve, note),
    onSuccess: async () => {
      setRejecting(null);
      await refresh();
    },
  });
  return (
    <div className="grid gap-6">
      <Card>
        <CardHeader>
          <CardTitle as="h2" className="text-lg">
            Tài khoản ngân hàng chờ xác minh
          </CardTitle>
        </CardHeader>
        <CardContent className="grid gap-2 text-sm">
          <Loading query={banks} label="tài khoản" />
          {banks.data?.length === 0 && (
            <p className="text-muted-foreground">Không có tài khoản chờ xác minh.</p>
          )}
          <ErrorText error={rejecting === null ? review.error : null} />
          <ul className="grid gap-2">
            {banks.data?.map((account) => (
              <li key={account.id} className="grid gap-2 rounded-xl border p-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span>
                    <span className="font-semibold">{account.workerName}</span>
                    <span className="block text-muted-foreground">
                      {account.bankName} ·{' '}
                      <span className="font-mono">
                        {account.accountNumber ?? account.accountNumberMasked}
                      </span>{' '}
                      · {account.accountHolder}
                    </span>
                  </span>
                  <StatusBadge {...BANK_STATUS[account.status]} />
                </div>
                {rejecting === account.id ? (
                  <ReasonForm
                    label="Lý do từ chối"
                    submitLabel="Từ chối"
                    variant="destructive"
                    min={5}
                    pending={review.isPending}
                    error={review.error}
                    onCancel={() => setRejecting(null)}
                    onSubmit={(note) => review.mutate({ id: account.id, approve: false, note })}
                  />
                ) : (
                  <div className="flex gap-2">
                    <Button
                      size="sm"
                      disabled={review.isPending}
                      onClick={() => review.mutate({ id: account.id, approve: true, note: '' })}
                    >
                      Xác minh
                    </Button>
                    <Button size="sm" variant="outline" onClick={() => setRejecting(account.id)}>
                      Từ chối
                    </Button>
                  </div>
                )}
              </li>
            ))}
          </ul>
        </CardContent>
      </Card>
      <section className="grid gap-3">
        <h2 className="text-lg font-bold">Lệnh rút tiền (mô phỏng, không chuyển tiền thật)</h2>
        <StatusFilter value={status} onChange={setStatus} options={WITHDRAWAL_STATUS} />
        <Loading query={withdrawals} label="lệnh rút" />
        <ul className="grid gap-3">
          {withdrawals.data?.length === 0 && (
            <p className="text-sm text-muted-foreground">Không có lệnh rút.</p>
          )}
          {withdrawals.data?.map((item) => (
            <WithdrawalItem key={item.id} item={item} />
          ))}
        </ul>
      </section>
    </div>
  );
}

const NEXT: Record<
  string,
  { decision: string; label: string; note: boolean; variant?: 'outline' | 'destructive' }[]
> = {
  REQUESTED: [
    { decision: 'APPROVE', label: 'Duyệt', note: false },
    { decision: 'REJECT', label: 'Từ chối', note: true, variant: 'destructive' },
  ],
  APPROVED: [
    { decision: 'PROCESS', label: 'Bắt đầu chuyển', note: false },
    { decision: 'REJECT', label: 'Từ chối', note: true, variant: 'destructive' },
  ],
  PROCESSING: [
    { decision: 'PAID', label: 'Đã chuyển', note: false },
    { decision: 'FAILED', label: 'Thất bại', note: true, variant: 'destructive' },
    { decision: 'UNCERTAIN', label: 'Chưa rõ kết quả', note: true, variant: 'outline' },
  ],
  UNCERTAIN: [
    { decision: 'PAID', label: 'Đã chuyển', note: true },
    { decision: 'FAILED', label: 'Thất bại', note: true, variant: 'destructive' },
  ],
};

function WithdrawalItem({ item }: { item: Withdrawal }) {
  const refresh = useAdminRefresh();
  const [pending, setPending] = useState<{ decision: string; label: string } | null>(null);
  const decide = useMutation({
    mutationFn: ({ decision, note }: { decision: string; note: string }) =>
      adminFinanceApi.decideWithdrawal(item.id, decision, note),
    onSuccess: async () => {
      setPending(null);
      await refresh();
    },
  });
  const status = WITHDRAWAL_STATUS[item.status];
  return (
    <li className="grid gap-2 rounded-2xl border bg-card p-4 text-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span>
          <span className="font-semibold">{item.workerName}</span> ·{' '}
          <span className="font-bold tabular-nums">{money(item.amount)}</span>
          <span className="block text-muted-foreground">
            {item.bankName} · <span className="font-mono">{item.accountNumberMasked}</span> ·{' '}
            {item.accountHolder} · {formatDateTime(item.requestedAt)}
          </span>
          {item.note && <span className="block text-muted-foreground">Ghi chú: {item.note}</span>}
        </span>
        <StatusBadge {...status} />
      </div>
      {pending ? (
        <ReasonForm
          label={`Ghi chú cho thao tác "${pending.label}"`}
          submitLabel={pending.label}
          min={5}
          pending={decide.isPending}
          error={decide.error}
          onCancel={() => setPending(null)}
          onSubmit={(note) => decide.mutate({ decision: pending.decision, note })}
        />
      ) : (
        <div className="flex flex-wrap gap-2">
          {(NEXT[item.status] ?? []).map((next) => (
            <Button
              key={next.decision}
              size="sm"
              variant={next.variant ?? 'default'}
              disabled={decide.isPending}
              onClick={() =>
                next.note ? setPending(next) : decide.mutate({ decision: next.decision, note: '' })
              }
            >
              {next.label}
            </Button>
          ))}
        </div>
      )}
      {!pending && <ErrorText error={decide.error} />}
    </li>
  );
}

// --- settlement ---------------------------------------------------------------------------------

export function SettlementsSection() {
  const refresh = useAdminRefresh();
  const [status, setStatus] = useState('PENDING');
  const earnings = useQuery({
    queryKey: key('settlements', status),
    queryFn: () => adminFinanceApi.settlements(status),
  });
  const run = useMutation({ mutationFn: adminFinanceApi.runSettlement, onSuccess: refresh });
  return (
    <div className="grid gap-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <StatusFilter
          value={status}
          onChange={setStatus}
          options={{
            PENDING: 'Chờ đối soát',
            HELD: 'Tạm giữ',
            SETTLED: 'Đã đối soát',
            REVERSED: 'Đã hoàn',
          }}
        />
        <Button disabled={run.isPending} onClick={() => run.mutate()}>
          {run.isPending ? 'Đang chạy…' : 'Chạy đối soát ngay'}
        </Button>
      </div>
      {run.data && (
        <p role="status" className="text-sm text-success-strong">
          Đã đối soát {run.data.settled} khoản.
        </p>
      )}
      <p className="text-sm text-muted-foreground">
        Tác vụ đối soát chạy định kỳ và có tính lũy đẳng: mỗi khoản chỉ được chuyển một lần, bỏ qua
        khoản đang tranh chấp.
      </p>
      <Loading query={earnings} label="thu nhập" />
      {earnings.data && (
        <DataTable
          rows={earnings.data}
          rowKey={(row) => row.id}
          empty="Không có khoản thu nhập."
          columns={[
            { header: 'Thợ', cell: (row) => row.workerName },
            { header: 'Lịch hẹn', cell: (row) => `#${row.bookingId}` },
            { header: 'Đến hạn', cell: (row) => formatDateTime(row.settleAfter) },
            {
              header: 'Ghi chú',
              cell: (row) =>
                row.holdReason ??
                (row.settledAt ? `Đối soát ${formatDateTime(row.settledAt)}` : '—'),
            },
            { header: 'Số tiền', align: 'right', cell: (row) => money(row.remainingAmount) },
          ]}
        />
      )}
    </div>
  );
}

// --- refunds -----------------------------------------------------------------------------------

export function RefundsSection() {
  const refresh = useAdminRefresh();
  const [status, setStatus] = useState('');
  const [resolving, setResolving] = useState<{ id: number; completed: boolean } | null>(null);
  const refunds = useQuery({
    queryKey: key('refunds', status),
    queryFn: () => adminFinanceApi.refunds(status),
  });
  const execute = useMutation({ mutationFn: adminFinanceApi.executeRefund, onSuccess: refresh });
  const resolve = useMutation({
    mutationFn: ({ note }: { note: string }) =>
      adminFinanceApi.resolveRefund(resolving!.id, resolving!.completed, note),
    onSuccess: async () => {
      setResolving(null);
      await refresh();
    },
  });
  return (
    <div className="grid gap-4">
      <StatusFilter value={status} onChange={setStatus} options={REFUND_STATUS} />
      <Loading query={refunds} label="hoàn tiền" />
      <ErrorText error={execute.error} />
      <ul className="grid gap-3">
        {refunds.data?.length === 0 && (
          <p className="text-sm text-muted-foreground">Không có hoàn tiền.</p>
        )}
        {refunds.data?.map((refund) => (
          <li key={refund.id} className="grid gap-2 rounded-2xl border bg-card p-4 text-sm">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <span>
                <span className="font-bold tabular-nums">{money(refund.amount)}</span> ·{' '}
                {METHOD_LABEL[refund.method]} ·{' '}
                <Link
                  className="text-primary underline"
                  to={`/admin/finance/payments/${refund.invoiceId}`}
                >
                  Hóa đơn #{refund.invoiceId}
                </Link>
                <span className="block text-muted-foreground">
                  {refund.kind === 'EXCESS_PAYMENT' ? 'Khoản thanh toán thừa' : refund.reason} · phí
                  hoàn {money(refund.commissionReversed)}
                  {refund.method === 'VNPAY' &&
                    refund.status === 'COMPLETED' &&
                    !refund.providerConfirmed &&
                    ' · mô phỏng, chưa có xác nhận từ VNPay'}
                </span>
              </span>
              <StatusBadge {...REFUND_STATUS[refund.status]} />
            </div>
            {resolving?.id === refund.id ? (
              <ReasonForm
                label="Ghi chú xử lý"
                submitLabel={resolving.completed ? 'Đánh dấu hoàn tất' : 'Đánh dấu thất bại'}
                min={5}
                variant={resolving.completed ? 'default' : 'destructive'}
                pending={resolve.isPending}
                error={resolve.error}
                onCancel={() => setResolving(null)}
                onSubmit={(note) => resolve.mutate({ note })}
              />
            ) : (
              <div className="flex flex-wrap gap-2">
                {refund.method === 'VNPAY' &&
                  ['PENDING', 'FAILED', 'PROCESSING'].includes(refund.status) && (
                    <Button
                      size="sm"
                      disabled={execute.isPending}
                      onClick={() => execute.mutate(refund.id)}
                    >
                      {refund.status === 'PENDING' ? 'Gửi hoàn tiền VNPay' : 'Thử lại với VNPay'}
                    </Button>
                  )}
                {['AWAITING_CONFIRMATION', 'PROCESSING'].includes(refund.status) && (
                  <>
                    <Button
                      size="sm"
                      variant="outline"
                      onClick={() => setResolving({ id: refund.id, completed: true })}
                    >
                      Xác nhận hoàn tất
                    </Button>
                    <Button
                      size="sm"
                      variant="ghost"
                      onClick={() => setResolving({ id: refund.id, completed: false })}
                    >
                      Thất bại
                    </Button>
                  </>
                )}
              </div>
            )}
          </li>
        ))}
      </ul>
    </div>
  );
}

// --- disputes ----------------------------------------------------------------------------------

export function DisputesSection() {
  const [status, setStatus] = useState('OPEN');
  const disputes = useQuery({
    queryKey: key('disputes', status),
    queryFn: () => adminFinanceApi.disputes(status),
  });
  const bookings = useQuery({
    queryKey: key('disputed-bookings'),
    queryFn: adminFinanceApi.disputedBookings,
  });
  return (
    <div className="grid gap-6">
      <section className="grid gap-3">
        <h2 className="text-lg font-bold">Tranh chấp thanh toán</h2>
        <p className="text-sm text-muted-foreground">
          Chỉ khoản tiền liên quan bị tạm giữ. Lịch sử tin nhắn của lịch hẹn được giữ lại trong mục{' '}
          <Link className="text-primary underline" to="/admin/chat-disputes">
            Tranh chấp dịch vụ
          </Link>
          .
        </p>
        <StatusFilter
          value={status}
          onChange={setStatus}
          options={{ OPEN: 'Đang mở', RESOLVED: 'Đã xử lý' }}
        />
        <Loading query={disputes} label="tranh chấp" />
        <ul className="grid gap-3">
          {disputes.data?.length === 0 && (
            <p className="text-sm text-muted-foreground">Không có tranh chấp.</p>
          )}
          {disputes.data?.map((item) => (
            <DisputeItem key={item.id} item={item} />
          ))}
        </ul>
      </section>
      <section className="grid gap-3">
        <h2 className="text-lg font-bold">Lịch hẹn tranh chấp kết quả dịch vụ</h2>
        <p className="text-sm text-muted-foreground">
          Xác định số tiền cuối cùng (ví dụ hoàn thành một phần). Số tiền 0 nghĩa là không phải
          thanh toán.
        </p>
        <Loading query={bookings} label="lịch hẹn tranh chấp" />
        <ul className="grid gap-3">
          {bookings.data?.length === 0 && (
            <p className="text-sm text-muted-foreground">Không có lịch hẹn đang tranh chấp.</p>
          )}
          {bookings.data?.map((item) => (
            <DisputedBookingItem key={item.bookingId} item={item} />
          ))}
        </ul>
      </section>
    </div>
  );
}

function DisputeItem({ item }: { item: PaymentDispute }) {
  const refresh = useAdminRefresh();
  const ids = {
    outcome: useId(),
    labor: useId(),
    material: useId(),
    refundC: useId(),
    refundM: useId(),
    note: useId(),
  };
  const before = item.stage === 'BEFORE_PAYMENT';
  const [outcome, setOutcome] = useState(before ? 'PAYABLE' : 'RELEASED');
  const resolve = useMutation({
    mutationFn: (body: Record<string, unknown>) => adminFinanceApi.resolveDispute(item.id, body),
    onSuccess: refresh,
  });
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const num = (name: string) => {
      const value = String(data.get(name) ?? '').replace(/\D/g, '');
      return value === '' ? null : Number(value);
    };
    resolve.mutate({
      outcome,
      laborCost: num('laborCost'),
      materialCost: num('materialCost'),
      inspectionOnly: false,
      refundCommissionable: num('refundCommissionable'),
      refundMaterial: num('refundMaterial'),
      note: String(data.get('note') ?? ''),
    });
  }
  return (
    <li className="grid gap-3 rounded-2xl border bg-card p-4 text-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span>
          <span className="font-semibold">
            {item.openedByRole === 'CUSTOMER' ? 'Khách hàng' : 'Thợ'} ·{' '}
            {before ? 'trước thanh toán' : 'sau thanh toán'}
          </span>{' '}
          ·{' '}
          <Link className="text-primary underline" to={`/admin/finance/payments/${item.invoiceId}`}>
            Hóa đơn #{item.invoiceId}
          </Link>
          <span className="block wrap-anywhere text-muted-foreground">{item.reason}</span>
          {item.heldAmount > 0 && (
            <span className="block">Đang tạm giữ {money(item.heldAmount)}</span>
          )}
        </span>
        <StatusBadge
          label={item.status === 'OPEN' ? 'Đang mở' : 'Đã xử lý'}
          tone={item.status === 'OPEN' ? 'warning' : 'muted'}
        />
      </div>
      {item.status === 'RESOLVED' ? (
        item.resolutionNote && (
          <p className="text-muted-foreground">Kết quả: {item.resolutionNote}</p>
        )
      ) : (
        <form
          onSubmit={submit}
          className="grid gap-3 rounded-xl border bg-background p-3"
          noValidate
        >
          <div className="grid max-w-sm gap-1.5">
            <Label htmlFor={ids.outcome}>Kết quả</Label>
            <NativeSelect
              id={ids.outcome}
              value={outcome}
              onChange={(event) => setOutcome(event.target.value)}
            >
              {before ? (
                <>
                  <option value="PAYABLE">Giữ nguyên hóa đơn</option>
                  <option value="ADJUSTED">Điều chỉnh số tiền</option>
                  <option value="WAIVED">Miễn thanh toán</option>
                </>
              ) : (
                <>
                  <option value="RELEASED">Giải phóng tiền cho thợ</option>
                  <option value="REFUNDED">Hoàn tiền cho khách</option>
                </>
              )}
            </NativeSelect>
          </div>
          {outcome === 'ADJUSTED' && (
            <div className="grid gap-3 sm:grid-cols-2">
              <div className="grid gap-1.5">
                <Label htmlFor={ids.labor}>Tiền công mới</Label>
                <Input id={ids.labor} name="laborCost" inputMode="numeric" />
              </div>
              <div className="grid gap-1.5">
                <Label htmlFor={ids.material}>Vật tư mới</Label>
                <Input id={ids.material} name="materialCost" inputMode="numeric" />
              </div>
            </div>
          )}
          {outcome === 'REFUNDED' && (
            <div className="grid gap-3 sm:grid-cols-2">
              <div className="grid gap-1.5">
                <Label htmlFor={ids.refundC}>Hoàn phần tiền công</Label>
                <Input id={ids.refundC} name="refundCommissionable" inputMode="numeric" />
              </div>
              <div className="grid gap-1.5">
                <Label htmlFor={ids.refundM}>Hoàn phần vật tư</Label>
                <Input id={ids.refundM} name="refundMaterial" inputMode="numeric" />
              </div>
            </div>
          )}
          <div className="grid gap-1.5">
            <Label htmlFor={ids.note}>Kết quả xử lý (gửi cho hai bên, bắt buộc)</Label>
            <Textarea id={ids.note} name="note" maxLength={500} />
          </div>
          <ErrorText error={resolve.error} />
          <Button type="submit" className="justify-self-start" disabled={resolve.isPending}>
            {resolve.isPending ? 'Đang lưu…' : 'Xử lý tranh chấp'}
          </Button>
        </form>
      )}
    </li>
  );
}

function DisputedBookingItem({
  item,
}: {
  item: import('@/features/finance/admin-api').DisputedBooking;
}) {
  const refresh = useAdminRefresh();
  const ids = { labor: useId(), material: useId(), note: useId() };
  const resolve = useMutation({
    mutationFn: (body: {
      laborCost: number;
      materialCost: number;
      inspectionOnly: boolean;
      note: string;
    }) => adminFinanceApi.resolveBooking(item.bookingId, body),
    onSuccess: refresh,
  });
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const num = (name: string) => Number(String(data.get(name) ?? '').replace(/\D/g, '') || '0');
    resolve.mutate({
      laborCost: num('laborCost'),
      materialCost: num('materialCost'),
      inspectionOnly: false,
      note: String(data.get('note') ?? ''),
    });
  }
  return (
    <li className="grid gap-3 rounded-2xl border bg-card p-4 text-sm">
      <p>
        <span className="font-semibold">{item.requestTitle}</span> · Lịch hẹn #{item.bookingId}
        <span className="block text-muted-foreground">
          {item.customerName} / {item.workerName} · Giá đã duyệt{' '}
          {money(item.laborCost + item.materialCost)}
        </span>
        {item.reason && <span className="block wrap-anywhere">{item.reason}</span>}
      </p>
      <form onSubmit={submit} className="grid gap-3 rounded-xl border bg-background p-3" noValidate>
        <div className="grid gap-3 sm:grid-cols-2">
          <div className="grid gap-1.5">
            <Label htmlFor={ids.labor}>Tiền công cuối cùng</Label>
            <Input
              id={ids.labor}
              name="laborCost"
              inputMode="numeric"
              defaultValue={item.laborCost}
            />
          </div>
          <div className="grid gap-1.5">
            <Label htmlFor={ids.material}>Vật tư cuối cùng</Label>
            <Input
              id={ids.material}
              name="materialCost"
              inputMode="numeric"
              defaultValue={item.materialCost}
            />
          </div>
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={ids.note}>Căn cứ quyết định (bắt buộc)</Label>
          <Textarea id={ids.note} name="note" maxLength={500} />
        </div>
        <ErrorText error={resolve.error} />
        <Button type="submit" className="justify-self-start" disabled={resolve.isPending}>
          Chốt số tiền
        </Button>
      </form>
    </li>
  );
}

// --- reconciliation ----------------------------------------------------------------------------

export function ReconciliationSection() {
  const refresh = useAdminRefresh();
  const attempts = useQuery({
    queryKey: key('reconciliation'),
    queryFn: adminFinanceApi.reconciliation,
  });
  const reconcile = useMutation({ mutationFn: adminFinanceApi.reconcile, onSuccess: refresh });
  return (
    <div className="grid gap-4">
      <p className="text-sm text-muted-foreground">
        Giao dịch chưa có kết quả, hết hạn, sai lệch số tiền hoặc thanh toán thừa. “Đối soát” hỏi
        trực tiếp VNPay (querydr) và chỉ áp dụng kết quả đã xác minh chữ ký.
      </p>
      <ErrorText error={reconcile.error} />
      <Loading query={attempts} label="giao dịch" />
      {attempts.data && (
        <DataTable
          rows={attempts.data}
          rowKey={(row) => row.id}
          empty="Không có giao dịch cần đối soát."
          columns={[
            {
              header: 'Mã',
              cell: (row) => <span className="font-mono text-xs">{row.txnRef}</span>,
            },
            {
              header: 'Loại',
              cell: (row) =>
                row.purpose === 'INVOICE'
                  ? `Hóa đơn #${row.invoiceId}`
                  : `Nạp ví #${row.depositId}`,
            },
            {
              header: 'Trạng thái',
              cell: (row) =>
                `${ATTEMPT_STATUS[row.status] ?? row.status}${row.excessAmount > 0 ? ` · thừa ${money(row.excessAmount)}` : ''}`,
            },
            { header: 'Hết hạn', cell: (row) => formatDateTime(row.expiresAt) },
            { header: 'Số tiền', align: 'right', cell: (row) => money(row.amount) },
            {
              header: 'Thao tác',
              cell: (row) =>
                row.status === 'PENDING' || row.status === 'EXPIRED' ? (
                  <Button
                    size="sm"
                    variant="outline"
                    disabled={reconcile.isPending}
                    onClick={() => reconcile.mutate(row.id)}
                  >
                    Đối soát
                  </Button>
                ) : (
                  '—'
                ),
            },
          ]}
        />
      )}
    </div>
  );
}

// --- policy ------------------------------------------------------------------------------------

export function PolicySection() {
  const refresh = useAdminRefresh();
  const policy = useQuery({ queryKey: key('policy'), queryFn: adminFinanceApi.policy });
  const history = useQuery({
    queryKey: key('policy-history'),
    queryFn: adminFinanceApi.policyHistory,
  });
  const change = useMutation({ mutationFn: adminFinanceApi.changePolicy, onSuccess: refresh });
  return (
    <div className="grid gap-6">
      <Alert variant="info">
        <ShieldAlert aria-hidden="true" />
        <p>
          Mỗi thay đổi tạo một phiên bản chính sách mới và chỉ áp dụng cho lịch hẹn xác nhận sau đó;
          lịch hẹn đã xác nhận giữ nguyên tỷ lệ phí.
        </p>
      </Alert>
      <Loading query={policy} label="chính sách" />
      {policy.data && (
        <PolicyForm
          key={policy.data.id}
          policy={policy.data}
          pending={change.isPending}
          error={change.error}
          saved={change.isSuccess}
          onSubmit={(body) => change.mutate(body)}
        />
      )}
      {history.data && (
        <section className="grid gap-3">
          <h2 className="text-lg font-bold">Lịch sử phiên bản</h2>
          <DataTable
            rows={history.data}
            rowKey={(row) => row.id}
            empty="Chưa có lịch sử."
            columns={[
              { header: 'Phiên bản', cell: (row) => `#${row.id}` },
              { header: 'Phí', cell: (row) => `${row.commissionRateBps / 100}%` },
              { header: 'Hạn mức nợ', cell: (row) => money(row.debtLimit) },
              { header: 'Đối soát', cell: (row) => `${row.settlementHours} giờ` },
              { header: 'Lý do', cell: (row) => row.reason ?? 'Mặc định' },
              {
                header: 'Người tạo',
                cell: (row) => `${row.createdBy ?? 'Hệ thống'} · ${formatDateTime(row.createdAt)}`,
              },
            ]}
          />
        </section>
      )}
    </div>
  );
}

function PolicyForm({
  policy,
  pending,
  error,
  saved,
  onSubmit,
}: {
  policy: Policy;
  pending: boolean;
  error: unknown;
  saved: boolean;
  onSubmit: (body: Record<string, unknown>) => void;
}) {
  const id = useId();
  const fields: { name: string; label: string; value: number; suffix: string }[] = [
    {
      name: 'commissionRate',
      label: 'Tỷ lệ phí nền tảng',
      value: policy.commissionRateBps / 100,
      suffix: '%',
    },
    { name: 'debtLimit', label: 'Hạn mức công nợ', value: policy.debtLimit, suffix: '₫' },
    {
      name: 'debtRepaymentDays',
      label: 'Thời hạn trả nợ',
      value: policy.debtRepaymentDays,
      suffix: 'ngày',
    },
    { name: 'minDeposit', label: 'Nạp tối thiểu', value: policy.minDeposit, suffix: '₫' },
    { name: 'minWithdrawal', label: 'Rút tối thiểu', value: policy.minWithdrawal, suffix: '₫' },
    {
      name: 'settlementHours',
      label: 'Thời gian chờ đối soát',
      value: policy.settlementHours,
      suffix: 'giờ',
    },
    { name: 'withdrawalFee', label: 'Phí rút tiền', value: policy.withdrawalFee, suffix: '₫' },
    {
      name: 'cancellationFee',
      label: 'Phí hủy (chưa áp dụng)',
      value: policy.cancellationFee,
      suffix: '₫',
    },
  ];
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const num = (name: string) => Number(String(data.get(name) ?? '').replace(',', '.'));
    onSubmit({
      commissionRate: num('commissionRate') / 100,
      debtLimit: num('debtLimit'),
      debtRepaymentDays: num('debtRepaymentDays'),
      minDeposit: num('minDeposit'),
      minWithdrawal: num('minWithdrawal'),
      settlementHours: num('settlementHours'),
      withdrawalFee: num('withdrawalFee'),
      cancellationFee: num('cancellationFee'),
      reason: String(data.get('reason') ?? ''),
    });
  }
  return (
    <Card>
      <CardHeader>
        <CardTitle as="h2" className="text-lg">
          Phiên bản hiện tại #{policy.id}
        </CardTitle>
      </CardHeader>
      <CardContent>
        <form onSubmit={submit} className="grid gap-4" noValidate>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            {fields.map((field) => (
              <div key={field.name} className="grid gap-1.5">
                <Label htmlFor={`${id}-${field.name}`}>
                  {field.label} ({field.suffix})
                </Label>
                <Input
                  id={`${id}-${field.name}`}
                  name={field.name}
                  inputMode="decimal"
                  defaultValue={field.value}
                />
              </div>
            ))}
          </div>
          <div className="grid gap-1.5">
            <Label htmlFor={`${id}-reason`}>Lý do thay đổi (bắt buộc)</Label>
            <Textarea id={`${id}-reason`} name="reason" maxLength={500} />
          </div>
          <ErrorText error={error} />
          {saved && (
            <p role="status" className="text-sm text-success-strong">
              Đã tạo phiên bản chính sách mới.
            </p>
          )}
          <Button type="submit" className="justify-self-start" disabled={pending}>
            {pending ? 'Đang lưu…' : 'Tạo phiên bản mới'}
          </Button>
        </form>
      </CardContent>
    </Card>
  );
}

// --- audit -------------------------------------------------------------------------------------

export function AuditSection() {
  const [target, setTarget] = useState('');
  const [page, setPage] = useState(0);
  const audit = useQuery({
    queryKey: key('audit', target, page),
    queryFn: () => adminFinanceApi.audit(target, page),
  });
  return (
    <div className="grid gap-4">
      <StatusFilter
        value={target}
        onChange={(value) => {
          setTarget(value);
          setPage(0);
        }}
        options={{
          INVOICE: 'Hóa đơn',
          WALLET: 'Ví',
          WITHDRAWAL: 'Rút tiền',
          REFUND: 'Hoàn tiền',
          DISPUTE: 'Tranh chấp',
          POLICY: 'Chính sách',
          BOOKING: 'Lịch hẹn',
          BANK_ACCOUNT: 'Tài khoản ngân hàng',
        }}
      />
      <Loading query={audit} label="nhật ký" />
      {audit.data && (
        <>
          <DataTable
            rows={audit.data.items}
            rowKey={(row) => row.id}
            empty="Chưa có nhật ký."
            columns={[
              { header: 'Thời gian', cell: (row) => formatDateTime(row.createdAt) },
              {
                header: 'Người thực hiện',
                cell: (row) => `${row.actorName ?? 'Hệ thống'} (${row.actorRole})`,
              },
              {
                header: 'Thao tác',
                cell: (row) => <span className="font-mono text-xs">{row.action}</span>,
              },
              {
                header: 'Đối tượng',
                cell: (row) => `${row.targetType}${row.targetId ? ` #${row.targetId}` : ''}`,
              },
              {
                header: 'Lý do',
                cell: (row) => (
                  <span className="wrap-anywhere">
                    {row.reason ?? '—'}
                    {row.details && (
                      <span className="block text-xs text-muted-foreground">{row.details}</span>
                    )}
                  </span>
                ),
              },
            ]}
          />
          <Pager page={page} totalPages={audit.data.totalPages} onPage={setPage} />
        </>
      )}
    </div>
  );
}
