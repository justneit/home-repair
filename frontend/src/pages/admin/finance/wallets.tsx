import { keepPreviousData, useMutation, useQuery } from '@tanstack/react-query';
import { useId, useState } from 'react';
import { Link } from 'react-router';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { adminFinanceApi } from '@/features/finance/admin-api';
import { financeKeys } from '@/features/finance/api';
import {
  AmountForm,
  DataTable,
  MoneyLine,
  ReasonForm,
  StatusBadge,
} from '@/features/finance/components/FinanceBits';
import { DEBT_KIND, money, RESTRICTION_LABEL, transactionLabel } from '@/features/finance/labels';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { Pager } from '@/pages/admin/finance/shared';
import { useAdminRefresh } from '@/pages/admin/finance/use-admin-refresh';

export function WalletsSection() {
  const searchId = useId();
  const [q, setQ] = useState('');
  const [restricted, setRestricted] = useState(false);
  const [page, setPage] = useState(0);
  const list = useQuery({
    queryKey: [...financeKeys.admin, 'wallets', q, restricted, page],
    queryFn: () => adminFinanceApi.wallets(q, restricted, page),
    placeholderData: keepPreviousData,
  });
  return (
    <div className="grid gap-4">
      <div className="flex flex-wrap items-end gap-3">
        <div className="grid min-w-60 flex-1 gap-1.5">
          <Label htmlFor={searchId}>Tìm thợ</Label>
          <Input
            id={searchId}
            value={q}
            placeholder="Tên hoặc email"
            onChange={(event) => {
              setQ(event.target.value);
              setPage(0);
            }}
          />
        </div>
        <label className="flex h-11 items-center gap-2 text-sm font-semibold">
          <input
            type="checkbox"
            className="size-4 accent-primary"
            checked={restricted}
            onChange={(event) => {
              setRestricted(event.target.checked);
              setPage(0);
            }}
          />
          Chỉ ví bị hạn chế
        </label>
      </div>
      {list.isPending && <p role="status">Đang tải…</p>}
      {list.isError && <p role="alert">Không thể tải danh sách ví.</p>}
      {list.data && (
        <>
          <DataTable
            rows={list.data.items}
            rowKey={(row) => row.walletId}
            empty="Không có ví phù hợp."
            columns={[
              {
                header: 'Thợ',
                cell: (row) => (
                  <Link
                    className="font-semibold text-primary underline-offset-4 hover:underline"
                    to={`/admin/finance/wallets/${row.walletId}`}
                  >
                    {row.workerName}
                  </Link>
                ),
              },
              {
                header: 'Tình trạng',
                cell: (row) =>
                  row.status === 'FROZEN' ? (
                    <StatusBadge label="Tạm khóa" tone="destructive" />
                  ) : row.restricted ? (
                    <StatusBadge label="Bị hạn chế" tone="warning" />
                  ) : (
                    <StatusBadge label="Bình thường" tone="success" />
                  ),
              },
              { header: 'Khả dụng', align: 'right', cell: (row) => money(row.available) },
              { header: 'Chờ đối soát', align: 'right', cell: (row) => money(row.pending) },
              { header: 'Ký quỹ', align: 'right', cell: (row) => money(row.deposit) },
              { header: 'Công nợ', align: 'right', cell: (row) => money(row.debt) },
              {
                header: 'Quá hạn',
                align: 'right',
                cell: (row) => (row.overdue > 0 ? money(row.overdue) : '—'),
              },
            ]}
          />
          <Pager page={page} totalPages={list.data.totalPages} onPage={setPage} />
        </>
      )}
    </div>
  );
}

type Action = 'adjust' | 'freeze' | 'depositRefund' | null;

export function WalletDetailView({ id }: { id: number }) {
  const refresh = useAdminRefresh();
  const ids = { bucket: useId(), direction: useId() };
  const [action, setAction] = useState<Action>(null);
  const [bucket, setBucket] = useState('AVAILABLE');
  const [direction, setDirection] = useState('INCREASE');
  const [amount, setAmount] = useState<number | null>(null);
  const detail = useQuery({
    queryKey: [...financeKeys.admin, 'wallet', id],
    queryFn: () => adminFinanceApi.wallet(id),
  });
  const done = async () => {
    setAction(null);
    setAmount(null);
    await refresh();
  };
  const adjust = useMutation({
    mutationFn: (reason: string) =>
      adminFinanceApi.adjust(id, { bucket, direction, amount: amount!, reason }),
    onSuccess: done,
  });
  const freeze = useMutation({
    mutationFn: (reason: string) =>
      adminFinanceApi.freeze(id, detail.data?.wallet.status !== 'FROZEN', reason),
    onSuccess: done,
  });
  const depositRefund = useMutation({
    mutationFn: (reason: string) => adminFinanceApi.refundDeposit(id, amount!, reason),
    onSuccess: done,
  });

  if (detail.isPending) return <p role="status">Đang tải ví…</p>;
  if (detail.isError) return <p role="alert">Không tìm thấy ví.</p>;
  const { wallet, summary, debts, ledger } = detail.data;
  const frozen = wallet.status === 'FROZEN';

  return (
    <div className="grid gap-6">
      <Link to="/admin/finance/wallets" className="text-sm font-semibold text-primary underline">
        ← Danh sách ví
      </Link>
      <div className="grid gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="flex flex-wrap items-center gap-2 text-lg">
              {wallet.workerName}
              {frozen && <StatusBadge label="Tạm khóa" tone="destructive" />}
            </CardTitle>
          </CardHeader>
          <CardContent className="grid gap-3 text-sm">
            <p className="text-muted-foreground">
              {wallet.email} · Ví #{wallet.walletId}
            </p>
            <dl className="grid gap-2">
              <MoneyLine label="Khả dụng" value={wallet.available} />
              <MoneyLine label="Chờ đối soát" value={wallet.pending} />
              <MoneyLine label="Ký quỹ" value={wallet.deposit} />
              <MoneyLine label="Tạm khóa" value={wallet.locked} />
              <MoneyLine label="Công nợ" value={wallet.debt} />
              <MoneyLine label="Giữ chỗ phí" value={wallet.reserved} />
              <MoneyLine label="Có thể rút" value={summary.standing.withdrawable} strong />
            </dl>
            {summary.standing.restrictions.length > 0 && (
              <ul className="list-disc pl-5 text-warning-strong">
                {summary.standing.restrictions.map((item) => (
                  <li key={item}>{RESTRICTION_LABEL[item]}</li>
                ))}
              </ul>
            )}
          </CardContent>
        </Card>
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Thao tác (có lý do và nhật ký)
            </CardTitle>
          </CardHeader>
          <CardContent className="grid gap-3 text-sm">
            {action === null && (
              <div className="flex flex-wrap gap-2">
                <Button variant="outline" onClick={() => setAction('adjust')}>
                  Điều chỉnh bù trừ
                </Button>
                <Button
                  variant="outline"
                  disabled={wallet.deposit <= 0}
                  onClick={() => setAction('depositRefund')}
                >
                  Hoàn tiền ký quỹ
                </Button>
                <Button
                  variant={frozen ? 'default' : 'destructive'}
                  onClick={() => setAction('freeze')}
                >
                  {frozen ? 'Mở khóa ví' : 'Tạm khóa ví'}
                </Button>
              </div>
            )}
            {action === 'adjust' && amount === null && (
              <>
                <div className="grid gap-3 sm:grid-cols-2">
                  <div className="grid gap-1.5">
                    <Label htmlFor={ids.bucket}>Số dư</Label>
                    <NativeSelect
                      id={ids.bucket}
                      value={bucket}
                      onChange={(event) => setBucket(event.target.value)}
                    >
                      <option value="AVAILABLE">Khả dụng</option>
                      <option value="DEPOSIT">Ký quỹ</option>
                      <option value="DEBT">Công nợ</option>
                    </NativeSelect>
                  </div>
                  <div className="grid gap-1.5">
                    <Label htmlFor={ids.direction}>Chiều</Label>
                    <NativeSelect
                      id={ids.direction}
                      value={direction}
                      onChange={(event) => setDirection(event.target.value)}
                    >
                      <option value="INCREASE">Tăng</option>
                      <option value="DECREASE">Giảm</option>
                    </NativeSelect>
                  </div>
                </div>
                <AmountForm
                  label="Số tiền điều chỉnh"
                  submitLabel="Tiếp tục"
                  pending={false}
                  error={null}
                  onCancel={() => setAction(null)}
                  onSubmit={setAmount}
                />
              </>
            )}
            {action === 'adjust' && amount !== null && (
              <ReasonForm
                label={`Lý do ${direction === 'INCREASE' ? 'tăng' : 'giảm'} ${money(amount)}`}
                submitLabel="Ghi bút toán điều chỉnh"
                pending={adjust.isPending}
                error={adjust.error}
                onCancel={() => setAmount(null)}
                onSubmit={(reason) => adjust.mutate(reason)}
              />
            )}
            {action === 'depositRefund' && amount === null && (
              <AmountForm
                label="Số tiền ký quỹ hoàn lại (mô phỏng)"
                submitLabel="Tiếp tục"
                max={wallet.deposit}
                pending={false}
                error={null}
                onCancel={() => setAction(null)}
                onSubmit={setAmount}
              />
            )}
            {action === 'depositRefund' && amount !== null && (
              <ReasonForm
                label={`Lý do hoàn ${money(amount)} ký quỹ`}
                submitLabel="Hoàn ký quỹ"
                pending={depositRefund.isPending}
                error={depositRefund.error}
                onCancel={() => setAmount(null)}
                onSubmit={(reason) => depositRefund.mutate(reason)}
              />
            )}
            {action === 'freeze' && (
              <ReasonForm
                label={frozen ? 'Lý do mở khóa' : 'Lý do tạm khóa'}
                submitLabel={frozen ? 'Mở khóa' : 'Tạm khóa'}
                variant={frozen ? 'default' : 'destructive'}
                pending={freeze.isPending}
                error={freeze.error}
                onCancel={() => setAction(null)}
                onSubmit={(reason) => freeze.mutate(reason)}
              />
            )}
          </CardContent>
        </Card>
      </div>
      <section className="grid gap-3">
        <h2 className="text-lg font-bold">Công nợ</h2>
        <DataTable
          rows={debts}
          rowKey={(row) => row.id}
          empty="Không có công nợ."
          columns={[
            { header: 'Loại', cell: (row) => DEBT_KIND[row.kind] ?? row.kind },
            { header: 'Trạng thái', cell: (row) => (row.status === 'OPEN' ? 'Đang nợ' : 'Đã trả') },
            { header: 'Hạn', cell: (row) => formatDateTime(row.dueAt) },
            { header: 'Ban đầu', align: 'right', cell: (row) => money(row.originalAmount) },
            { header: 'Còn lại', align: 'right', cell: (row) => money(row.outstandingAmount) },
          ]}
        />
      </section>
      <section className="grid gap-3">
        <h2 className="text-lg font-bold">Bút toán gần đây</h2>
        <DataTable
          rows={ledger}
          rowKey={(row) => row.id}
          empty="Chưa có bút toán."
          columns={[
            { header: 'Loại', cell: (row) => transactionLabel(row.type) },
            { header: 'Lý do', cell: (row) => row.reason ?? row.description },
            { header: 'Thời gian', cell: (row) => formatDateTime(row.createdAt) },
            { header: 'Khả dụng', align: 'right', cell: (row) => money(row.available, true) },
            { header: 'Ký quỹ', align: 'right', cell: (row) => money(row.deposit, true) },
            { header: 'Công nợ', align: 'right', cell: (row) => money(row.debt, true) },
          ]}
        />
      </section>
    </div>
  );
}
