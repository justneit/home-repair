import { keepPreviousData, useMutation, useQuery } from '@tanstack/react-query';
import { Download } from 'lucide-react';
import { useState } from 'react';
import { PageHeader } from '@/components/PageHeader';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { adminApi, adminKeys, type ReportParams } from '@/features/admin/api';
import {
  CategorySelect,
  Field,
  KpiCard,
  PeriodFilter,
  QueryState,
  ReportTableView,
  TrendChart,
} from '@/features/admin/components/AdminBits';
import { defaultPeriod } from '@/features/admin/period';
import {
  ACCOUNT_STATUS,
  AVAILABILITY_LABEL,
  DISPUTE_CATEGORY,
  label,
  ROLE_LABEL,
  VERIFICATION_STATUS,
} from '@/features/admin/labels';
import { BOOKING_STATUS_LABEL, CLOSURE_REASON_LABEL } from '@/features/bookings/lib/labels';
import { ErrorText } from '@/features/finance/components/FinanceBits';
import { cn } from '@/lib/utils';

const KINDS = [
  { key: 'users', label: 'Người dùng', filters: false },
  { key: 'services', label: 'Dịch vụ & lịch hẹn', filters: true },
  { key: 'workers', label: 'Hiệu suất thợ', filters: true },
  { key: 'finance', label: 'Tài chính', filters: false },
  { key: 'quality', label: 'Chất lượng', filters: true },
] as const;

/** Translates enum values shown in report tables. */
function translate(column: string, value: string) {
  switch (column) {
    case 'role':
      return ROLE_LABEL[value] ?? value;
    case 'status':
    case 'accountStatus':
      return (
        ACCOUNT_STATUS[value]?.label ??
        (BOOKING_STATUS_LABEL as Record<string, string>)[value] ??
        value
      );
    case 'verification':
      return label(VERIFICATION_STATUS, value);
    case 'availability':
      return AVAILABILITY_LABEL[value] ?? value;
    case 'reason':
      return (CLOSURE_REASON_LABEL as Record<string, string>)[value] ?? value;
    case 'category':
      return DISPUTE_CATEGORY[value] ?? value;
    default:
      return value;
  }
}

export function AdminReportsPage() {
  const [kind, setKind] = useState<(typeof KINDS)[number]['key']>('services');
  const [period, setPeriod] = useState(defaultPeriod(30));
  const [granularity, setGranularity] = useState('');
  const [categoryId, setCategoryId] = useState('');
  const [province, setProvince] = useState('');
  const [status, setStatus] = useState('');
  const current = KINDS.find((item) => item.key === kind)!;
  const params: ReportParams = {
    from: period.from,
    to: period.to,
    granularity,
    ...(current.filters ? { categoryId, province: province.trim(), status } : {}),
  };
  const report = useQuery({
    queryKey: adminKeys.report(kind, params),
    queryFn: () => adminApi.report(kind, params),
    placeholderData: keepPreviousData,
  });
  const download = useMutation({
    mutationFn: () => adminApi.exportReport(kind, params),
    onSuccess: (blob) => {
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = `homivo-${kind}-${period.from}-${period.to}.csv`;
      link.click();
      URL.revokeObjectURL(url);
    },
  });
  const data = report.data;

  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Báo cáo & phân tích"
        title="Báo cáo"
        description="Tổng hợp từ dữ liệu thực tế. Kỳ tính theo ngày giờ Việt Nam; tỷ lệ không có mẫu số hiển thị “—”."
        actions={
          <Button variant="outline" onClick={() => download.mutate()} disabled={download.isPending}>
            <Download aria-hidden="true" />
            {download.isPending ? 'Đang xuất…' : 'Xuất CSV (Excel)'}
          </Button>
        }
      />
      <ErrorText error={download.error} />
      <nav aria-label="Loại báo cáo" className="-mx-1 overflow-x-auto pb-1">
        <ul className="flex w-max gap-2 px-1">
          {KINDS.map((item) => (
            <li key={item.key}>
              <button
                type="button"
                aria-pressed={kind === item.key}
                onClick={() => setKind(item.key)}
                className={cn(
                  'inline-flex h-9 items-center rounded-full border px-4 text-sm font-semibold whitespace-nowrap outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40',
                  kind === item.key
                    ? 'border-highlight bg-highlight text-highlight-foreground'
                    : 'bg-card hover:bg-accent',
                )}
              >
                {item.label}
              </button>
            </li>
          ))}
        </ul>
      </nav>
      <PeriodFilter value={period} onChange={setPeriod}>
        {kind !== 'workers' && (
          <Field label="Gộp theo">
            {(id) => (
              <NativeSelect
                id={id}
                value={granularity}
                onChange={(event) => setGranularity(event.target.value)}
              >
                <option value="">Tự động</option>
                <option value="DAY">Ngày</option>
                <option value="MONTH">Tháng</option>
                <option value="YEAR">Năm</option>
              </NativeSelect>
            )}
          </Field>
        )}
        {current.filters && (
          <>
            <Field label="Danh mục">
              {(id) => <CategorySelect id={id} value={categoryId} onChange={setCategoryId} />}
            </Field>
            <Field label="Mã tỉnh/thành">
              {(id) => (
                <Input
                  id={id}
                  className="w-28"
                  value={province}
                  placeholder="VD: 01"
                  onChange={(event) => setProvince(event.target.value)}
                />
              )}
            </Field>
            <Field label="Trạng thái lịch">
              {(id) => (
                <NativeSelect
                  id={id}
                  value={status}
                  onChange={(event) => setStatus(event.target.value)}
                >
                  <option value="">Tất cả</option>
                  {Object.entries(BOOKING_STATUS_LABEL).map(([key, text]) => (
                    <option key={key} value={key}>
                      {text}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </Field>
          </>
        )}
      </PeriodFilter>
      <QueryState query={report} label="báo cáo" />
      {data && (
        <div
          className={cn('grid gap-6', report.isFetching && 'opacity-70')}
          aria-busy={report.isFetching}
        >
          <h2 className="text-2xl font-bold">{data.title}</h2>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {data.metrics.map((metric) => (
              <KpiCard key={metric.key} metric={metric} />
            ))}
          </div>
          {data.series.map((series) => (
            <Card key={series.key}>
              <CardContent className="pt-6">
                <TrendChart series={series} />
              </CardContent>
            </Card>
          ))}
          {data.tables.map((table) => (
            <ReportTableView key={table.key} table={table} translate={translate} />
          ))}
          {data.notes.length > 0 && (
            <ul className="grid list-disc gap-1 pl-5 text-sm text-muted-foreground">
              {data.notes.map((note) => (
                <li key={note}>{note}</li>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
