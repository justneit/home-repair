import { useQuery } from '@tanstack/react-query';
import { AlertTriangle, ArrowUpRight } from 'lucide-react';
import { useState } from 'react';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { adminApi, adminKeys, type Activity } from '@/features/admin/api';
import {
  Distribution,
  KpiCard,
  PeriodFilter,
  QueryState,
  TrendChart,
} from '@/features/admin/components/AdminBits';
import { defaultPeriod, splitSeries } from '@/features/admin/period';
import { BOOKING_STATUS_LABEL } from '@/features/bookings/lib/labels';
import type { BookingStatus } from '@/features/bookings/types';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { cn } from '@/lib/utils';

const ACTIVITY_LABEL: Record<Activity['type'], string> = {
  USER: 'Người dùng',
  REQUEST: 'Yêu cầu',
  BOOKING: 'Lịch',
  DISPUTE: 'Khiếu nại',
  ADMIN: 'Quản trị',
};

const SHORTCUTS = [
  { to: '/admin/users', label: 'Người dùng' },
  { to: '/admin/bookings', label: 'Lịch dịch vụ' },
  { to: '/admin/disputes', label: 'Khiếu nại' },
  { to: '/admin/finance', label: 'Tài chính' },
  { to: '/admin/reports', label: 'Báo cáo' },
  { to: '/admin/audit-logs', label: 'Nhật ký' },
];

export function AdminHomePage() {
  const [period, setPeriod] = useState(defaultPeriod(30));
  const dashboard = useQuery({
    queryKey: adminKeys.dashboard(period.from, period.to),
    queryFn: () => adminApi.dashboard(period.from, period.to),
  });
  const data = dashboard.data;

  return (
    <div className="grid gap-8">
      <PageHeader
        eyebrow="Tổng quan"
        title="Bảng điều khiển quản trị"
        description="Số liệu thực tế của nền tảng trong khoảng thời gian đã chọn, so với kỳ liền trước có cùng độ dài."
      />
      <PeriodFilter value={period} onChange={setPeriod} />
      <QueryState query={dashboard} label="bảng điều khiển" />
      {data && (
        <>
          <section aria-labelledby="tasks-title" className="grid gap-3">
            <h2 id="tasks-title" className="text-xl font-bold">
              Việc cần xử lý
            </h2>
            <ul className="grid gap-3 sm:grid-cols-2 lg:grid-cols-5">
              {data.tasks.map((task) => (
                <li key={task.key}>
                  <Link
                    to={task.link}
                    className={cn(
                      'grid h-full gap-1 rounded-2xl border bg-card p-4 outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40',
                      task.urgent && task.count > 0 && 'border-warning/40',
                    )}
                  >
                    <span className="flex items-center gap-2 text-2xl font-bold tabular-nums">
                      {task.count}
                      {task.urgent && task.count > 0 && (
                        <AlertTriangle
                          className="size-4 text-warning-strong"
                          aria-label="Cần ưu tiên"
                        />
                      )}
                    </span>
                    <span className="text-sm text-muted-foreground">{task.label}</span>
                  </Link>
                </li>
              ))}
            </ul>
          </section>

          <section aria-labelledby="kpi-title" className="grid gap-3">
            <h2 id="kpi-title" className="text-xl font-bold">
              Chỉ số trong kỳ
            </h2>
            <p className="text-sm text-muted-foreground">
              Kỳ so sánh: {data.previousFrom.split('-').reverse().join('/')} –{' '}
              {data.previousTo.split('-').reverse().join('/')}
            </p>
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-5">
              {data.kpis.map((metric) => (
                <KpiCard key={metric.key} metric={metric} emphasis={metric.key === 'gmv'} />
              ))}
            </div>
          </section>

          <section aria-labelledby="snapshot-title" className="grid gap-3">
            <h2 id="snapshot-title" className="text-xl font-bold">
              Hiện trạng
            </h2>
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
              {data.snapshot.map((metric) => (
                <KpiCard key={metric.key} metric={metric} />
              ))}
            </div>
          </section>

          <div className="grid gap-6 lg:grid-cols-2">
            <Card>
              <CardContent className="pt-6">
                <TrendChart
                  series={splitSeries(
                    data.trend,
                    ['requests', 'bookings'],
                    'Yêu cầu và lịch xác nhận',
                    'COUNT',
                  )}
                />
              </CardContent>
            </Card>
            <Card>
              <CardContent className="pt-6">
                <TrendChart series={splitSeries(data.trend, ['gmv'], 'GMV theo kỳ', 'VND')} />
              </CardContent>
            </Card>
            <Card>
              <CardContent className="pt-6">
                <Distribution
                  title="Yêu cầu theo danh mục"
                  slices={data.categories}
                  empty="Chưa có yêu cầu trong kỳ."
                />
              </CardContent>
            </Card>
            <Card>
              <CardContent className="pt-6">
                <Distribution
                  title="Trạng thái lịch xác nhận trong kỳ"
                  slices={data.bookingStatuses}
                  labelOf={(slice) => BOOKING_STATUS_LABEL[slice.key as BookingStatus] ?? slice.key}
                  empty="Chưa có lịch xác nhận trong kỳ."
                />
              </CardContent>
            </Card>
          </div>

          <div className="grid gap-6 lg:grid-cols-[2fr_1fr]">
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Hoạt động gần đây
                </CardTitle>
              </CardHeader>
              <CardContent>
                {data.activity.length === 0 ? (
                  <p className="text-sm text-muted-foreground">Chưa có hoạt động.</p>
                ) : (
                  <ul className="divide-y text-sm">
                    {data.activity.map((item) => (
                      <li key={`${item.type}-${item.link}-${item.at}`}>
                        <Link
                          to={item.link}
                          className="flex flex-wrap items-baseline justify-between gap-2 rounded-lg px-2 py-2.5 outline-none hover:bg-accent/60 focus-visible:ring-[3px] focus-visible:ring-ring/40"
                        >
                          <span className="grid gap-0.5">
                            <span className="font-medium">
                              <span className="text-muted-foreground">
                                {ACTIVITY_LABEL[item.type]} ·{' '}
                              </span>
                              {item.title}
                            </span>
                            {item.detail && (
                              <span className="text-xs text-muted-foreground">{item.detail}</span>
                            )}
                          </span>
                          <span className="text-xs text-muted-foreground">
                            {formatDateTime(item.at)}
                          </span>
                        </Link>
                      </li>
                    ))}
                  </ul>
                )}
              </CardContent>
            </Card>
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Đi tới
                </CardTitle>
              </CardHeader>
              <CardContent>
                <ul className="grid gap-2">
                  {SHORTCUTS.map((shortcut) => (
                    <li key={shortcut.to}>
                      <Link
                        to={shortcut.to}
                        className="group flex items-center justify-between rounded-xl border px-4 py-3 text-sm font-medium outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40"
                      >
                        {shortcut.label}
                        <ArrowUpRight
                          className="size-4 text-muted-foreground group-hover:text-primary"
                          aria-hidden="true"
                        />
                      </Link>
                    </li>
                  ))}
                </ul>
              </CardContent>
            </Card>
          </div>
        </>
      )}
    </div>
  );
}
