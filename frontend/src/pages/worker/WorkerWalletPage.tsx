import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  ArrowDownToLine,
  ArrowUpFromLine,
  Building2,
  Clock,
  Landmark,
  Lock,
  PiggyBank,
  Receipt,
  Wallet,
} from 'lucide-react';
import { useId, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { Link } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { getApiError } from '@/features/auth/lib/error-messages';
import {
  financeKeys,
  newIdempotencyKey,
  workerFinanceApi,
  type TransactionFilter,
} from '@/features/finance/api';
import {
  AmountForm,
  ErrorText,
  ProviderBadge,
  StatusBadge,
} from '@/features/finance/components/FinanceBits';
import {
  BANK_STATUS,
  DEBT_KIND,
  money,
  percent,
  RESTRICTION_LABEL,
  TRANSACTION_TYPE,
  transactionLabel,
  WITHDRAWAL_STATUS,
} from '@/features/finance/labels';
import type { WalletTransaction, WalletView } from '@/features/finance/types';
import { formatDateTime } from '@/features/service-requests/lib/labels';

export function WorkerWalletPage() {
  const wallet = useQuery({
    queryKey: financeKeys.wallet,
    queryFn: workerFinanceApi.wallet,
    retry: false,
  });

  if (wallet.isPending) return <p role="status">Đang tải ví…</p>;
  if (wallet.isError) {
    return (
      <>
        <PageHeader title="Ví của tôi" />
        <Alert variant={getApiError(wallet.error)?.status === 404 ? 'info' : 'destructive'}>
          <Wallet aria-hidden="true" />
          <p>
            {getApiError(wallet.error)?.status === 404
              ? 'Ví được tạo tự động khi hồ sơ thợ của bạn được duyệt.'
              : 'Không thể tải ví. Vui lòng thử lại.'}
          </p>
        </Alert>
      </>
    );
  }
  return <WalletContent view={wallet.data} />;
}

function WalletContent({ view }: { view: WalletView }) {
  const { summary } = view;
  const { balances, standing, policy } = summary;
  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Tài chính"
        title="Ví của tôi"
        description="Số dư được ghi nhận từ sổ cái; mọi thay đổi đều có giao dịch tương ứng."
        actions={
          <Link
            to="/worker/earnings"
            className="rounded-full px-3 py-2 text-sm font-semibold text-primary outline-none hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/40"
          >
            Thống kê thu nhập
          </Link>
        }
      />

      {summary.status === 'FROZEN' && (
        <Alert variant="destructive">
          <Lock aria-hidden="true" />
          <div>
            <p className="font-semibold">Ví đang tạm khóa</p>
            {summary.statusReason && <p>{summary.statusReason}</p>}
          </div>
        </Alert>
      )}
      {standing.restrictions.length > 0 && (
        <Alert variant="warning">
          <AlertTriangle aria-hidden="true" />
          <div className="grid gap-1">
            <p className="font-semibold">Bạn tạm thời không thể gửi báo giá hoặc nhận việc mới</p>
            <ul className="list-disc pl-5">
              {standing.restrictions.map((item) => (
                <li key={item}>{RESTRICTION_LABEL[item]}</li>
              ))}
            </ul>
            <p>Nạp tiền vào ví để thanh toán công nợ (công nợ được trừ trước) và mở lại hạn chế.</p>
          </div>
        </Alert>
      )}

      <section aria-label="Số dư" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="grid gap-3 rounded-3xl bg-primary p-6 text-primary-foreground sm:col-span-2 lg:row-span-2">
          <IconTile icon={Wallet} tone="highlight" />
          <p className="text-sm font-semibold opacity-90">Số dư khả dụng</p>
          <p className="text-4xl font-extrabold tabular-nums">{money(balances.available)}</p>
          <p className="text-sm opacity-90">
            Có thể rút:{' '}
            <span className="font-bold tabular-nums">{money(standing.withdrawable)}</span>
          </p>
          <p className="text-xs opacity-80">
            Tiền khách thanh toán qua VNPay chuyển vào đây sau {policy.settlementHours} giờ. Số có
            thể rút đã trừ công nợ và phí giữ chỗ cho việc đang nhận.
          </p>
        </div>
        <BalanceTile
          icon={Clock}
          label="Chờ đối soát"
          value={balances.pending}
          hint={`Thu nhập VNPay trong ${policy.settlementHours} giờ chờ đối soát.`}
        />
        <BalanceTile
          icon={PiggyBank}
          label="Ký quỹ"
          value={balances.deposit}
          hint="Tiền bạn nạp để trả phí nền tảng cho việc thanh toán tiền mặt."
        />
        <BalanceTile
          icon={Receipt}
          label="Công nợ"
          value={balances.debt}
          warn={balances.debt > 0}
          hint={`Phí nền tảng chưa trả. Hạn mức ${money(standing.debtLimit)}, trả trong ${policy.debtRepaymentDays} ngày.`}
        />
        <BalanceTile
          icon={Lock}
          label="Tạm khóa"
          value={balances.locked}
          hint={`Đang chờ rút tiền hoặc tạm giữ do tranh chấp. Giữ chỗ phí cho việc đang nhận: ${money(balances.reserved)}.`}
        />
      </section>

      <Card>
        <CardContent className="grid gap-2 text-sm sm:grid-cols-3">
          <Fact label="Phí nền tảng" value={`${percent(policy.commissionRate)} tiền công`} />
          <Fact label="Khả năng nhận việc" value={money(Math.max(0, standing.capacity))} />
          <Fact
            label="Hạn công nợ gần nhất"
            value={standing.nextDebtDue ? formatDateTime(standing.nextDebtDue) : 'Không có'}
          />
        </CardContent>
      </Card>

      <div className="grid gap-6 lg:grid-cols-2">
        <DepositCard view={view} />
        <WithdrawCard view={view} />
      </div>
      <BankAccountCard view={view} />
      <DebtsCard />
      <TransactionsCard />
      <HistoryCard view={view} />
    </div>
  );
}

function BalanceTile({
  icon,
  label,
  value,
  hint,
  warn,
}: {
  icon: typeof Wallet;
  label: string;
  value: number;
  hint: string;
  warn?: boolean;
}) {
  return (
    <div className="grid content-start gap-2 rounded-3xl border bg-card p-6">
      <div className="flex items-center gap-2">
        <IconTile icon={icon} />
        <p className="font-semibold">{label}</p>
      </div>
      <p className={`text-2xl font-bold tabular-nums ${warn ? 'text-destructive-strong' : ''}`}>
        {money(value)}
      </p>
      <p className="text-xs text-muted-foreground">{hint}</p>
    </div>
  );
}

function Fact({ label, value }: { label: string; value: ReactNode }) {
  return (
    <div className="grid gap-0.5">
      <span className="text-muted-foreground">{label}</span>
      <span className="font-semibold">{value}</span>
    </div>
  );
}

function useRefreshWallet() {
  const client = useQueryClient();
  return () => client.invalidateQueries({ queryKey: financeKeys.all });
}

function DepositCard({ view }: { view: WalletView }) {
  const policy = view.summary.policy;
  const deposit = useMutation({
    mutationFn: workerFinanceApi.deposit,
    onSuccess: (started) => window.location.assign(started.paymentUrl),
  });
  return (
    <Card>
      <CardHeader>
        <CardTitle as="h2" className="flex items-center gap-2 text-lg">
          <ArrowDownToLine className="size-5" aria-hidden="true" />
          Nạp tiền qua VNPay
        </CardTitle>
      </CardHeader>
      <CardContent className="grid gap-3 text-sm">
        <p className="text-muted-foreground">
          Tối thiểu {money(policy.minDeposit)}. Tiền nạp được dùng trả công nợ trước, phần còn lại
          vào ký quỹ. Số dư chỉ thay đổi khi VNPay xác nhận.
        </p>
        <ProviderBadge mode={view.deposits[0]?.providerMode ?? null} />
        <AmountForm
          label="Số tiền nạp"
          submitLabel={deposit.isPending ? 'Đang mở VNPay…' : 'Nạp tiền'}
          initial={Math.max(policy.minDeposit, view.summary.balances.debt)}
          min={policy.minDeposit}
          pending={deposit.isPending}
          error={deposit.error}
          onSubmit={(amount) => deposit.mutate(amount)}
        />
      </CardContent>
    </Card>
  );
}

function WithdrawCard({ view }: { view: WalletView }) {
  const refresh = useRefreshWallet();
  const { standing, policy } = view.summary;
  const key = useRef(newIdempotencyKey());
  const [done, setDone] = useState('');
  const withdraw = useMutation({
    mutationFn: (amount: number) => workerFinanceApi.withdraw(amount, key.current),
    onSuccess: async () => {
      key.current = newIdempotencyKey();
      setDone('Đã gửi yêu cầu rút tiền. Số tiền được tạm khóa cho đến khi xử lý xong.');
      await refresh();
    },
  });
  const verified = view.bankAccount?.status === 'VERIFIED';
  return (
    <Card>
      <CardHeader>
        <CardTitle as="h2" className="flex items-center gap-2 text-lg">
          <ArrowUpFromLine className="size-5" aria-hidden="true" />
          Rút tiền (mô phỏng)
        </CardTitle>
      </CardHeader>
      <CardContent className="grid gap-3 text-sm">
        <p className="text-muted-foreground">
          Tối thiểu {money(policy.minWithdrawal)}, phí {money(policy.withdrawalFee)}. Đây là quy
          trình mô phỏng: không có tiền thật được chuyển.
        </p>
        {!verified ? (
          <Alert variant="info">
            <Landmark aria-hidden="true" />
            <p>Cần tài khoản ngân hàng đã được quản trị viên xác minh để rút tiền.</p>
          </Alert>
        ) : standing.withdrawable < policy.minWithdrawal ? (
          <p className="rounded-xl border bg-background p-3">
            Số có thể rút ({money(standing.withdrawable)}) chưa đạt mức tối thiểu.
          </p>
        ) : (
          <AmountForm
            label="Số tiền rút"
            submitLabel="Gửi yêu cầu rút"
            min={policy.minWithdrawal}
            max={standing.withdrawable}
            hint={`Tối đa ${money(standing.withdrawable)} về ${view.bankAccount?.bankName} ${view.bankAccount?.accountNumberMasked}`}
            pending={withdraw.isPending}
            error={withdraw.error}
            onSubmit={(amount) => {
              setDone('');
              withdraw.mutate(amount);
            }}
          />
        )}
        {done && (
          <p role="status" className="font-medium text-success-strong">
            {done}
          </p>
        )}
      </CardContent>
    </Card>
  );
}

function BankAccountCard({ view }: { view: WalletView }) {
  const refresh = useRefreshWallet();
  const account = view.bankAccount;
  const [editing, setEditing] = useState(!account);
  const ids = { bank: useId(), number: useId(), holder: useId() };
  const save = useMutation({
    mutationFn: workerFinanceApi.saveBankAccount,
    onSuccess: async () => {
      setEditing(false);
      await refresh();
    },
  });
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    save.mutate({
      bankName: String(data.get('bankName') ?? ''),
      accountNumber: String(data.get('accountNumber') ?? ''),
      accountHolder: String(data.get('accountHolder') ?? ''),
    });
  }
  const status = account ? BANK_STATUS[account.status] : null;
  return (
    <Card>
      <CardHeader>
        <CardTitle as="h2" className="flex items-center gap-2 text-lg">
          <Building2 className="size-5" aria-hidden="true" />
          Tài khoản nhận tiền
        </CardTitle>
      </CardHeader>
      <CardContent className="grid gap-3 text-sm">
        {account && !editing && (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border p-3">
            <div>
              <p className="font-semibold">
                {account.bankName} · {account.accountNumberMasked}
              </p>
              <p className="text-muted-foreground">{account.accountHolder}</p>
              {account.reviewNote && (
                <p className="text-muted-foreground">Ghi chú: {account.reviewNote}</p>
              )}
            </div>
            <div className="flex items-center gap-2">
              {status && <StatusBadge label={status.label} tone={status.tone} />}
              <Button variant="outline" size="sm" onClick={() => setEditing(true)}>
                Thay đổi
              </Button>
            </div>
          </div>
        )}
        {editing && (
          <form onSubmit={submit} className="grid gap-3 sm:grid-cols-3" noValidate>
            <div className="grid gap-1.5">
              <Label htmlFor={ids.bank}>Ngân hàng</Label>
              <Input id={ids.bank} name="bankName" defaultValue={account?.bankName} required />
            </div>
            <div className="grid gap-1.5">
              <Label htmlFor={ids.number}>Số tài khoản</Label>
              <Input
                id={ids.number}
                name="accountNumber"
                inputMode="numeric"
                autoComplete="off"
                required
              />
            </div>
            <div className="grid gap-1.5">
              <Label htmlFor={ids.holder}>Chủ tài khoản</Label>
              <Input
                id={ids.holder}
                name="accountHolder"
                defaultValue={account?.accountHolder}
                required
              />
            </div>
            <div className="grid gap-2 sm:col-span-3">
              <p className="text-xs text-muted-foreground">
                Tài khoản mới hoặc thay đổi cần quản trị viên xác minh lại trước khi rút tiền.
              </p>
              <ErrorText error={save.error} />
              <div className="flex gap-2">
                <Button type="submit" disabled={save.isPending}>
                  {save.isPending ? 'Đang lưu…' : 'Lưu tài khoản'}
                </Button>
                {account && (
                  <Button type="button" variant="ghost" onClick={() => setEditing(false)}>
                    Hủy
                  </Button>
                )}
              </div>
            </div>
          </form>
        )}
      </CardContent>
    </Card>
  );
}

function DebtsCard() {
  const [now] = useState(Date.now);
  const debts = useQuery({ queryKey: financeKeys.debts, queryFn: workerFinanceApi.debts });
  const open = (debts.data ?? []).filter((debt) => debt.status === 'OPEN');
  if (!debts.data || open.length === 0) return null;
  return (
    <Card>
      <CardHeader>
        <CardTitle as="h2" className="text-lg">
          Công nợ cần thanh toán
        </CardTitle>
      </CardHeader>
      <CardContent>
        <ul className="grid gap-2 text-sm">
          {open.map((debt) => {
            const overdue = new Date(debt.dueAt).getTime() < now;
            return (
              <li
                key={debt.id}
                className="flex flex-wrap items-center justify-between gap-2 rounded-xl border p-3"
              >
                <div>
                  <p className="font-semibold">{DEBT_KIND[debt.kind] ?? debt.kind}</p>
                  <p className="text-muted-foreground">
                    Hạn {formatDateTime(debt.dueAt)}
                    {debt.bookingId && (
                      <>
                        {' · '}
                        <Link
                          className="text-primary underline"
                          to={`/worker/bookings/${debt.bookingId}`}
                        >
                          Lịch hẹn #{debt.bookingId}
                        </Link>
                      </>
                    )}
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  {overdue && <StatusBadge label="Quá hạn" tone="destructive" />}
                  <span className="font-bold tabular-nums">{money(debt.outstandingAmount)}</span>
                </div>
              </li>
            );
          })}
        </ul>
      </CardContent>
    </Card>
  );
}

function TransactionsCard() {
  const [filter, setFilter] = useState<TransactionFilter>({ page: 0 });
  const ids = { type: useId(), from: useId(), to: useId() };
  const list = useQuery({
    queryKey: financeKeys.transactions(filter),
    queryFn: () => workerFinanceApi.transactions(filter),
    placeholderData: keepPreviousData,
  });
  const page = list.data;
  return (
    <Card>
      <CardHeader>
        <CardTitle as="h2" className="text-lg">
          Lịch sử giao dịch
        </CardTitle>
      </CardHeader>
      <CardContent className="grid gap-4 text-sm">
        <div className="grid gap-3 sm:grid-cols-3">
          <div className="grid gap-1.5">
            <Label htmlFor={ids.type}>Loại giao dịch</Label>
            <NativeSelect
              id={ids.type}
              value={filter.type ?? ''}
              onChange={(event) => setFilter({ ...filter, type: event.target.value, page: 0 })}
            >
              <option value="">Tất cả</option>
              {Object.entries(TRANSACTION_TYPE).map(([value, label]) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </NativeSelect>
          </div>
          <div className="grid gap-1.5">
            <Label htmlFor={ids.from}>Từ ngày</Label>
            <Input
              id={ids.from}
              type="date"
              value={filter.from ?? ''}
              onChange={(event) => setFilter({ ...filter, from: event.target.value, page: 0 })}
            />
          </div>
          <div className="grid gap-1.5">
            <Label htmlFor={ids.to}>Đến ngày</Label>
            <Input
              id={ids.to}
              type="date"
              value={filter.to ?? ''}
              onChange={(event) => setFilter({ ...filter, to: event.target.value, page: 0 })}
            />
          </div>
        </div>
        {list.isPending && <p role="status">Đang tải giao dịch…</p>}
        {list.isError && <p role="alert">Không thể tải giao dịch.</p>}
        {page && page.items.length === 0 && (
          <p className="text-muted-foreground">Chưa có giao dịch nào.</p>
        )}
        {page && page.items.length > 0 && (
          <ul className="grid gap-2">
            {page.items.map((item) => (
              <TransactionRow key={item.id} item={item} />
            ))}
          </ul>
        )}
        {page && page.totalPages > 1 && (
          <nav
            aria-label="Phân trang giao dịch"
            className="flex items-center justify-between gap-2"
          >
            <Button
              variant="outline"
              size="sm"
              disabled={filter.page === 0}
              onClick={() => setFilter({ ...filter, page: filter.page - 1 })}
            >
              Trang trước
            </Button>
            <span className="text-muted-foreground">
              Trang {filter.page + 1}/{page.totalPages}
            </span>
            <Button
              variant="outline"
              size="sm"
              disabled={filter.page + 1 >= page.totalPages}
              onClick={() => setFilter({ ...filter, page: filter.page + 1 })}
            >
              Trang sau
            </Button>
          </nav>
        )}
      </CardContent>
    </Card>
  );
}

const BUCKETS: {
  key: keyof Pick<WalletTransaction, 'available' | 'pending' | 'deposit' | 'locked' | 'debt'>;
  label: string;
}[] = [
  { key: 'available', label: 'Khả dụng' },
  { key: 'pending', label: 'Chờ đối soát' },
  { key: 'deposit', label: 'Ký quỹ' },
  { key: 'locked', label: 'Tạm khóa' },
  { key: 'debt', label: 'Công nợ' },
];

function TransactionRow({ item }: { item: WalletTransaction }) {
  const changes = BUCKETS.filter(({ key }) => item[key] !== 0);
  const main = item.available + item.pending + item.deposit;
  return (
    <li className="rounded-xl border">
      <details>
        <summary className="flex cursor-pointer flex-wrap items-center justify-between gap-2 rounded-xl p-3 outline-none hover:bg-accent/60 focus-visible:ring-[3px] focus-visible:ring-ring/40">
          <span className="grid">
            <span className="font-semibold">{transactionLabel(item.type)}</span>
            <span className="text-xs text-muted-foreground">
              {formatDateTime(item.createdAt)}
              {item.requestTitle && ` · ${item.requestTitle}`}
            </span>
          </span>
          <span className="font-bold tabular-nums">{money(main, true)}</span>
        </summary>
        <dl className="grid gap-1.5 border-t p-3">
          <div className="flex justify-between gap-2">
            <dt className="text-muted-foreground">Mô tả</dt>
            <dd className="text-right">{item.description}</dd>
          </div>
          {item.reason && (
            <div className="flex justify-between gap-2">
              <dt className="text-muted-foreground">Lý do</dt>
              <dd className="text-right wrap-anywhere">{item.reason}</dd>
            </div>
          )}
          {changes.map(({ key, label }) => (
            <div key={key} className="flex justify-between gap-2">
              <dt className="text-muted-foreground">{label}</dt>
              <dd className="font-semibold tabular-nums">{money(item[key], true)}</dd>
            </div>
          ))}
          {item.bookingId && (
            <Link className="text-primary underline" to={`/worker/bookings/${item.bookingId}`}>
              Xem lịch hẹn
            </Link>
          )}
          <p className="font-mono text-xs text-muted-foreground">Mã bút toán #{item.id}</p>
        </dl>
      </details>
    </li>
  );
}

function HistoryCard({ view }: { view: WalletView }) {
  const refresh = useRefreshWallet();
  const cancel = useMutation({ mutationFn: workerFinanceApi.cancelWithdrawal, onSuccess: refresh });
  if (view.deposits.length === 0 && view.withdrawals.length === 0) return null;
  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <Card>
        <CardHeader>
          <CardTitle as="h2" className="text-lg">
            Lệnh rút tiền
          </CardTitle>
        </CardHeader>
        <CardContent className="grid gap-2 text-sm">
          {view.withdrawals.length === 0 && (
            <p className="text-muted-foreground">Chưa có lệnh rút.</p>
          )}
          <ErrorText error={cancel.error} />
          <ul className="grid gap-2">
            {view.withdrawals.map((item) => {
              const status = WITHDRAWAL_STATUS[item.status];
              return (
                <li key={item.id} className="grid gap-1 rounded-xl border p-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-bold tabular-nums">{money(item.amount)}</span>
                    <StatusBadge label={status.label} tone={status.tone} />
                  </div>
                  <p className="text-muted-foreground">
                    {item.bankName} {item.accountNumberMasked} · {formatDateTime(item.requestedAt)}
                  </p>
                  {item.note && <p className="text-muted-foreground">Ghi chú: {item.note}</p>}
                  {(item.status === 'REQUESTED' || item.status === 'APPROVED') && (
                    <Button
                      variant="ghost"
                      size="sm"
                      className="justify-self-start"
                      disabled={cancel.isPending}
                      onClick={() => cancel.mutate(item.id)}
                    >
                      Hủy lệnh rút
                    </Button>
                  )}
                </li>
              );
            })}
          </ul>
        </CardContent>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle as="h2" className="text-lg">
            Lịch sử nạp tiền
          </CardTitle>
        </CardHeader>
        <CardContent className="grid gap-2 text-sm">
          {view.deposits.length === 0 && (
            <p className="text-muted-foreground">Chưa có lần nạp nào.</p>
          )}
          <ul className="grid gap-2">
            {view.deposits.map((item) => (
              <li key={item.id} className="grid gap-1 rounded-xl border p-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="font-bold tabular-nums">{money(item.amount)}</span>
                  <StatusBadge
                    label={
                      {
                        PENDING: 'Đang chờ',
                        SUCCEEDED: 'Thành công',
                        FAILED: 'Thất bại',
                        EXPIRED: 'Hết hạn',
                      }[item.status] ?? item.status
                    }
                    tone={
                      item.status === 'SUCCEEDED'
                        ? 'success'
                        : item.status === 'PENDING'
                          ? 'info'
                          : 'muted'
                    }
                  />
                </div>
                <p className="text-muted-foreground">
                  {formatDateTime(item.createdAt)}
                  {item.appliedToDebt > 0 && ` · Trả công nợ ${money(item.appliedToDebt)}`}
                  {item.creditedToDeposit > 0 && ` · Vào ký quỹ ${money(item.creditedToDeposit)}`}
                </p>
                {item.status === 'PENDING' && item.paymentUrl && (
                  <Button
                    variant="outline"
                    size="sm"
                    className="justify-self-start"
                    onClick={() => window.location.assign(item.paymentUrl!)}
                  >
                    Tiếp tục thanh toán
                  </Button>
                )}
              </li>
            ))}
          </ul>
        </CardContent>
      </Card>
    </div>
  );
}
