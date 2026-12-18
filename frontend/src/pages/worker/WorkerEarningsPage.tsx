import { useQuery } from '@tanstack/react-query';
import { useId, useState } from 'react';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { financeKeys, workerFinanceApi } from '@/features/finance/api';
import { DataTable } from '@/features/finance/components/FinanceBits';
import { METHOD_LABEL, money } from '@/features/finance/labels';
import { formatDateTime } from '@/features/service-requests/lib/labels';

function isoDate(date: Date) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).format(date);
}

/** Income statistics: totals for a period, per month (Vietnam time) and recent paid jobs. */
export function WorkerEarningsPage() {
  const ids = { from: useId(), to: useId() };
  const today = new Date();
  const [from, setFrom] = useState(isoDate(new Date(today.getFullYear(), today.getMonth() - 5, 1)));
  const [to, setTo] = useState(isoDate(today));
  const earnings = useQuery({
    queryKey: financeKeys.earnings(from, to),
    queryFn: () => workerFinanceApi.earnings(from, to),
    enabled: from !== '' && to !== '' && from <= to,
  });
  const data = earnings.data;
  const peak = Math.max(1, ...(data?.months.map((month) => month.gross) ?? [1]));

  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Tài chính"
        title="Thống kê thu nhập"
        description="Doanh thu từ các lịch hẹn đã thanh toán, phí nền tảng và số tiền thực nhận."
        actions={
          <Link
            to="/worker/wallet"
            className="rounded-full px-3 py-2 text-sm font-semibold text-primary outline-none hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/40"
          >
            Về ví của tôi
          </Link>
        }
      />
      <div className="grid gap-3 sm:max-w-md sm:grid-cols-2">
        <div className="grid gap-1.5">
          <Label htmlFor={ids.from}>Từ ngày</Label>
          <Input
            id={ids.from}
            type="date"
            value={from}
            max={to}
            onChange={(e) => setFrom(e.target.value)}
          />
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={ids.to}>Đến ngày</Label>
          <Input
            id={ids.to}
            type="date"
            value={to}
            min={from}
            onChange={(e) => setTo(e.target.value)}
          />
        </div>
      </div>
      {earnings.isPending && <p role="status">Đang tải thống kê…</p>}
      {earnings.isError && <p role="alert">Không thể tải thống kê thu nhập.</p>}
      {data && (
        <>
          <section
            aria-label="Tổng quan thu nhập"
            className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4"
          >
            <div className="grid gap-1 rounded-3xl bg-primary p-6 text-primary-foreground sm:col-span-2">
              <p className="text-sm font-semibold opacity-90">Thực nhận</p>
              <p className="text-4xl font-extrabold tabular-nums">{money(data.net)}</p>
              <p className="text-sm opacity-90">{data.jobs} lịch hẹn đã thanh toán</p>
            </div>
            <Stat
              label="Doanh thu"
              value={money(data.gross)}
              hint={`VNPay ${money(data.onlineGross)} · Tiền mặt ${money(data.cashGross)}`}
            />
            <Stat
              label="Phí nền tảng"
              value={money(data.commission)}
              hint={
                data.refunded > 0
                  ? `Đã hoàn cho khách ${money(data.refunded)}`
                  : 'Không tính trên vật tư'
              }
            />
            <Stat
              label="Chờ đối soát"
              value={money(data.pendingEarnings)}
              hint="Thu nhập VNPay chưa vào số dư khả dụng"
            />
            <Stat
              label="Đã đối soát"
              value={money(data.settledEarnings)}
              hint="Đã chuyển vào số dư khả dụng"
            />
          </section>

          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Theo tháng
              </CardTitle>
            </CardHeader>
            <CardContent>
              {data.months.length === 0 ? (
                <p className="text-sm text-muted-foreground">
                  Chưa có thu nhập trong khoảng thời gian này.
                </p>
              ) : (
                <ul className="grid gap-3 text-sm">
                  {data.months.map((month) => (
                    <li key={month.month} className="grid gap-1">
                      <div className="flex flex-wrap justify-between gap-2">
                        <span className="font-semibold">
                          Tháng {month.month.split('-').reverse().join('/')}
                        </span>
                        <span className="tabular-nums">
                          {money(month.gross)} · thực nhận <strong>{money(month.net)}</strong>
                        </span>
                      </div>
                      <div className="h-2 rounded-full bg-secondary" aria-hidden="true">
                        <div
                          className="h-2 rounded-full bg-primary"
                          style={{ width: `${(month.gross / peak) * 100}%` }}
                        />
                      </div>
                      <span className="text-xs text-muted-foreground">
                        {month.jobs} lịch hẹn · phí nền tảng {money(month.commission)}
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </CardContent>
          </Card>

          <section className="grid gap-3">
            <h2 className="text-lg font-bold">Lịch hẹn gần đây</h2>
            <DataTable
              rows={data.recent}
              rowKey={(row) => row.bookingId}
              empty="Chưa có lịch hẹn đã thanh toán."
              columns={[
                {
                  header: 'Công việc',
                  cell: (row) => (
                    <Link
                      className="font-semibold text-primary underline-offset-4 hover:underline"
                      to={`/worker/bookings/${row.bookingId}`}
                    >
                      {row.requestTitle}
                    </Link>
                  ),
                },
                {
                  header: 'Thanh toán',
                  cell: (row) =>
                    `${row.method ? METHOD_LABEL[row.method] : '—'} · ${formatDateTime(row.paidAt)}`,
                },
                { header: 'Tổng', align: 'right', cell: (row) => money(row.total) },
                { header: 'Phí', align: 'right', cell: (row) => money(row.commission) },
                { header: 'Thực nhận', align: 'right', cell: (row) => money(row.net) },
              ]}
            />
          </section>
        </>
      )}
    </div>
  );
}

function Stat({ label, value, hint }: { label: string; value: string; hint: string }) {
  return (
    <div className="grid content-start gap-1 rounded-3xl border bg-card p-6">
      <p className="text-sm font-semibold text-muted-foreground">{label}</p>
      <p className="text-2xl font-bold tabular-nums">{value}</p>
      <p className="text-xs text-muted-foreground">{hint}</p>
    </div>
  );
}
