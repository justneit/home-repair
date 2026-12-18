import { useQuery } from '@tanstack/react-query';
import { ArrowDownRight, ArrowRight, ArrowUpRight } from 'lucide-react';
import { useId, useState, type FormEvent, type ReactNode } from 'react';
import { BlobImage } from '@/components/BlobImage';
import { Badge } from '@/components/ui/badge';
import { NativeSelect } from '@/components/ui/native-select';
import { Link } from 'react-router';
import { Button, buttonVariants } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import type { Metric, ReportTable, Series, Slice } from '@/features/admin/api';
import { change, formatValue, vietnamDate } from '@/features/admin/labels';
import { defaultPeriod, type Period } from '@/features/admin/period';
import {
  serviceCategoriesApi,
  serviceCategoryKeys,
} from '@/features/service-categories/api/service-categories-api';
import { cn } from '@/lib/utils';
import { apiClient } from '@/services/api-client';

/** Categorical series colors in fixed order (tokens validated for CVD and contrast). */
const SERIES = ['bg-chart-1', 'bg-chart-2', 'bg-chart-3'] as const;
const SERIES_STROKE = ['stroke-chart-1', 'stroke-chart-2', 'stroke-chart-3'] as const;
const SERIES_FILL = ['fill-chart-1', 'fill-chart-2', 'fill-chart-3'] as const;

export function QueryState({
  query,
  label,
}: {
  query: { isPending: boolean; isError: boolean; refetch?: () => unknown };
  label: string;
}) {
  if (query.isPending) {
    return (
      <p role="status" className="rounded-2xl border bg-card p-4 text-sm text-muted-foreground">
        Đang tải {label}…
      </p>
    );
  }
  if (query.isError) {
    return (
      <div
        role="alert"
        className="flex flex-wrap items-center gap-3 rounded-2xl border border-destructive/25 bg-destructive/8 p-4 text-sm text-destructive-strong"
      >
        Không thể tải {label}.
        {query.refetch && (
          <Button size="sm" variant="outline" onClick={() => void query.refetch?.()}>
            Thử lại
          </Button>
        )}
      </div>
    );
  }
  return null;
}

export function Empty({ children }: { children: ReactNode }) {
  return <p className="rounded-2xl border bg-card p-4 text-sm text-muted-foreground">{children}</p>;
}

export function StatusBadge({
  label,
  tone,
}: {
  label: string;
  tone: 'default' | 'success' | 'warning' | 'destructive' | 'info' | 'muted';
}) {
  return <Badge variant={tone}>{label}</Badge>;
}

// --- period filter ---------------------------------------------------------------------------------

const PRESETS = [
  { days: 7, label: '7 ngày' },
  { days: 30, label: '30 ngày' },
  { days: 90, label: '90 ngày' },
  { days: 365, label: '12 tháng' },
];

/** Date range (Vietnam calendar days, inclusive) with quick presets. */
export function PeriodFilter({
  value,
  onChange,
  children,
}: {
  value: Period;
  onChange: (period: Period) => void;
  children?: ReactNode;
}) {
  const id = useId();
  const [draft, setDraft] = useState(value);
  const [error, setError] = useState('');
  function submit(event: FormEvent) {
    event.preventDefault();
    if (!draft.from || !draft.to || draft.from > draft.to) {
      setError('Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.');
      return;
    }
    setError('');
    onChange(draft);
  }
  return (
    <form
      onSubmit={submit}
      aria-label="Bộ lọc thời gian"
      className="flex flex-wrap items-end gap-3 rounded-2xl border bg-card p-4"
      noValidate
    >
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-from`}>Từ ngày</Label>
        <Input
          id={`${id}-from`}
          type="date"
          value={draft.from}
          max={draft.to}
          onChange={(event) => setDraft({ ...draft, from: event.target.value })}
        />
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-to`}>Đến ngày</Label>
        <Input
          id={`${id}-to`}
          type="date"
          value={draft.to}
          max={vietnamDate()}
          onChange={(event) => setDraft({ ...draft, to: event.target.value })}
        />
      </div>
      {children}
      <Button type="submit">Áp dụng</Button>
      <div className="flex flex-wrap gap-1" role="group" aria-label="Khoảng nhanh">
        {PRESETS.map((preset) => {
          const period = defaultPeriod(preset.days);
          const active = period.from === value.from && period.to === value.to;
          return (
            <Button
              key={preset.days}
              type="button"
              size="sm"
              variant={active ? 'highlight' : 'ghost'}
              aria-pressed={active}
              onClick={() => {
                setDraft(period);
                setError('');
                onChange(period);
              }}
            >
              {preset.label}
            </Button>
          );
        })}
      </div>
      {error && (
        <p role="alert" className="w-full text-sm text-destructive-strong">
          {error}
        </p>
      )}
    </form>
  );
}

// --- metrics ---------------------------------------------------------------------------------------

export function KpiCard({ metric, emphasis }: { metric: Metric; emphasis?: boolean }) {
  const delta = change(metric.value, metric.previous, metric.unit);
  const Icon = !delta
    ? null
    : delta.direction > 0
      ? ArrowUpRight
      : delta.direction < 0
        ? ArrowDownRight
        : ArrowRight;
  return (
    <div
      className={cn(
        'grid content-start gap-1 rounded-3xl border p-5',
        emphasis ? 'border-primary bg-primary text-primary-foreground' : 'bg-card',
      )}
    >
      <p className={cn('text-sm font-semibold', emphasis ? 'opacity-90' : 'text-muted-foreground')}>
        {metric.label}
      </p>
      <p className="text-2xl font-bold tabular-nums">{formatValue(metric.value, metric.unit)}</p>
      {delta && Icon && (
        <p
          className={cn(
            'flex items-center gap-1 text-xs',
            emphasis ? 'opacity-90' : 'text-muted-foreground',
          )}
        >
          <Icon className="size-3.5" aria-hidden="true" />
          <span>
            {delta.text} so với kỳ trước ({formatValue(metric.previous, metric.unit)})
          </span>
        </p>
      )}
      {metric.note && (
        <p className={cn('text-xs', emphasis ? 'opacity-80' : 'text-muted-foreground')}>
          {metric.note}
        </p>
      )}
    </div>
  );
}

// --- charts ----------------------------------------------------------------------------------------

function bucketLabel(label: string) {
  const parts = label.split('-');
  if (parts.length === 3) return `${parts[2]}/${parts[1]}`;
  if (parts.length === 2) return `${parts[1]}/${parts[0]}`;
  return label;
}

/**
 * Time series of one unit (never two y-scales). One series is drawn as bars, two or three as
 * lines; a legend appears for two or more series. Hover or focus a period for its values; the
 * data is also available as a table.
 */
export function TrendChart({ series, height = 180 }: { series: Series; height?: number }) {
  const [active, setActive] = useState<number | null>(null);
  const lines = series.lines.slice(0, 3);
  const count = series.labels.length;
  const max = Math.max(1, ...lines.flatMap((line) => line.values));
  const total = lines.reduce((sum, line) => sum + line.values.reduce((a, b) => a + b, 0), 0);
  const width = Math.max(count * 12, 320);
  const step = width / Math.max(count, 1);
  const y = (value: number) => height - (value / max) * (height - 8);
  const labelEvery = Math.max(1, Math.ceil(count / 8));
  const bars = lines.length === 1;

  return (
    <figure className="grid gap-3">
      <figcaption className="flex flex-wrap items-center justify-between gap-2">
        <span className="font-heading text-base font-bold">{series.title}</span>
        {lines.length > 1 && (
          <ul className="flex flex-wrap gap-3 text-xs text-muted-foreground" aria-label="Chú giải">
            {lines.map((line, index) => (
              <li key={line.key} className="flex items-center gap-1.5">
                <span className={cn('h-0.5 w-4 rounded-full', SERIES[index])} aria-hidden="true" />
                {line.label}
              </li>
            ))}
          </ul>
        )}
      </figcaption>
      {total === 0 ? (
        <Empty>Không có dữ liệu trong khoảng thời gian này.</Empty>
      ) : (
        <div className="relative">
          <svg
            viewBox={`0 0 ${width} ${height + 20}`}
            className="h-auto w-full overflow-visible"
            role="img"
            aria-label={`${series.title}: ${count} kỳ, giá trị lớn nhất ${formatValue(max, series.unit)}`}
            onMouseLeave={() => setActive(null)}
          >
            <line
              x1={0}
              x2={width}
              y1={height}
              y2={height}
              className="stroke-border"
              strokeWidth={1}
            />
            <line
              x1={0}
              x2={width}
              y1={8}
              y2={8}
              className="stroke-border"
              strokeDasharray="2 4"
              strokeWidth={1}
            />
            {active !== null && (
              <line
                x1={step * active + step / 2}
                x2={step * active + step / 2}
                y1={0}
                y2={height}
                className="stroke-muted-foreground"
                strokeWidth={1}
              />
            )}
            {bars
              ? lines[0].values.map((value, index) => {
                  const barWidth = Math.max(2, step - 2);
                  const top = y(value);
                  return (
                    <rect
                      key={series.labels[index]}
                      x={step * index + 1}
                      y={top}
                      width={barWidth}
                      height={Math.max(0, height - top)}
                      rx={Math.min(4, barWidth / 2)}
                      className={cn(
                        SERIES_FILL[0],
                        active !== null && active !== index && 'opacity-50',
                      )}
                    />
                  );
                })
              : lines.map((line, index) => (
                  <polyline
                    key={line.key}
                    fill="none"
                    strokeWidth={2}
                    strokeLinejoin="round"
                    strokeLinecap="round"
                    className={SERIES_STROKE[index]}
                    points={line.values
                      .map((value, i) => `${step * i + step / 2},${y(value)}`)
                      .join(' ')}
                  />
                ))}
            {series.labels.map((label, index) =>
              index % labelEvery === 0 ? (
                <text
                  key={label}
                  x={step * index + step / 2}
                  y={height + 15}
                  textAnchor="middle"
                  className="fill-muted-foreground text-[10px]"
                >
                  {bucketLabel(label)}
                </text>
              ) : null,
            )}
            {series.labels.map((label, index) => (
              <rect
                key={`hit-${label}`}
                x={step * index}
                y={0}
                width={step}
                height={height}
                fill="transparent"
                onMouseEnter={() => setActive(index)}
              />
            ))}
          </svg>
          {active !== null && (
            <div
              role="status"
              className="pointer-events-none absolute top-0 z-10 grid gap-1 rounded-xl border bg-popover p-3 text-xs shadow-md"
              style={{
                left: `${Math.min(75, Math.max(0, ((active + 0.5) / count) * 100))}%`,
              }}
            >
              <p className="font-semibold">{bucketLabel(series.labels[active])}</p>
              {lines.map((line, index) => (
                <p key={line.key} className="flex items-center gap-2">
                  <span className={cn('size-2 rounded-full', SERIES[index])} aria-hidden="true" />
                  {line.label}:{' '}
                  <span className="font-semibold tabular-nums">
                    {formatValue(line.values[active], series.unit)}
                  </span>
                </p>
              ))}
            </div>
          )}
        </div>
      )}
      <details className="text-sm">
        <summary className="w-fit cursor-pointer rounded text-muted-foreground outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40">
          Xem dạng bảng
        </summary>
        <div className="mt-2 max-h-64 overflow-auto rounded-xl border">
          <table className="w-full text-xs">
            <thead className="sticky top-0 bg-background">
              <tr>
                <th scope="col" className="px-3 py-2 text-left">
                  Kỳ
                </th>
                {lines.map((line) => (
                  <th key={line.key} scope="col" className="px-3 py-2 text-right">
                    {line.label}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y">
              {series.labels.map((label, index) => (
                <tr key={label}>
                  <th scope="row" className="px-3 py-1.5 text-left font-normal">
                    {label}
                  </th>
                  {lines.map((line) => (
                    <td key={line.key} className="px-3 py-1.5 text-right tabular-nums">
                      {formatValue(line.values[index], series.unit)}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </figure>
  );
}

/** Horizontal bars of a categorical breakdown (one hue: it is magnitude, not identity). */
export function Distribution({
  title,
  slices,
  labelOf = (slice) => slice.label,
  empty = 'Chưa có dữ liệu.',
}: {
  title: string;
  slices: Slice[];
  labelOf?: (slice: Slice) => string;
  empty?: string;
}) {
  const total = slices.reduce((sum, slice) => sum + slice.count, 0);
  const max = Math.max(1, ...slices.map((slice) => slice.count));
  return (
    <figure className="grid gap-3">
      <figcaption className="font-heading text-base font-bold">{title}</figcaption>
      {total === 0 ? (
        <Empty>{empty}</Empty>
      ) : (
        <ul className="grid gap-2.5 text-sm">
          {slices.map((slice) => (
            <li key={slice.key} className="grid gap-1" title={`${labelOf(slice)}: ${slice.count}`}>
              <div className="flex justify-between gap-3">
                <span>{labelOf(slice)}</span>
                <span className="text-muted-foreground tabular-nums">
                  {slice.count} · {Math.round((slice.count / total) * 1000) / 10}%
                </span>
              </div>
              <div className="h-2 rounded-full bg-secondary" aria-hidden="true">
                <div
                  className="h-2 rounded-full bg-chart-1"
                  style={{ width: `${(slice.count / max) * 100}%` }}
                />
              </div>
            </li>
          ))}
        </ul>
      )}
    </figure>
  );
}

export function ReportTableView({
  table,
  translate,
}: {
  table: ReportTable;
  translate?: (column: string, value: string) => string;
}) {
  return (
    <section className="grid gap-3" aria-label={table.title}>
      <h3 className="font-heading text-base font-bold">{table.title}</h3>
      {table.rows.length === 0 ? (
        <Empty>Không có dữ liệu trong khoảng thời gian này.</Empty>
      ) : (
        <div className="overflow-x-auto rounded-2xl border bg-card">
          <table className="w-full text-sm">
            <thead>
              <tr className="bg-background text-xs tracking-wide text-muted-foreground uppercase">
                {table.columns.map((column) => (
                  <th
                    key={column.key}
                    scope="col"
                    className={cn(
                      'px-4 py-3 font-semibold whitespace-nowrap',
                      column.unit === 'TEXT' ? 'text-left' : 'text-right',
                    )}
                  >
                    {column.label}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y">
              {table.rows.map((row, index) => (
                <tr key={index} className="hover:bg-accent/60">
                  {table.columns.map((column, i) => {
                    const value = row[i];
                    const text =
                      column.unit === 'TEXT' && typeof value === 'string' && translate
                        ? translate(column.key, value)
                        : formatValue(value, column.unit);
                    return (
                      <td
                        key={column.key}
                        className={cn(
                          'px-4 py-2.5',
                          column.unit === 'TEXT' ? '' : 'text-right tabular-nums',
                        )}
                      >
                        {text}
                      </td>
                    );
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
}

/** Label/value pairs. */
export function Facts({ items }: { items: [string, ReactNode][] }) {
  return (
    <dl className="grid gap-x-6 gap-y-2 text-sm sm:grid-cols-2">
      {items.map(([term, value]) => (
        <div key={term} className="grid gap-0.5">
          <dt className="text-muted-foreground">{term}</dt>
          <dd className="font-medium break-words">{value ?? '—'}</dd>
        </div>
      ))}
    </dl>
  );
}

/** Small labelled search/filter field wrapper. */
export function Field({ label, children }: { label: string; children: (id: string) => ReactNode }) {
  const id = useId();
  return (
    <div className="grid min-w-40 gap-1.5">
      <Label htmlFor={id}>{label}</Label>
      {children(id)}
    </div>
  );
}

/** A router link styled as a button. */
export function LinkButton({
  to,
  children,
  variant = 'outline',
  size = 'sm',
}: {
  to: string;
  children: ReactNode;
  variant?: 'default' | 'outline' | 'ghost' | 'secondary' | 'highlight';
  size?: 'sm' | 'default';
}) {
  return (
    <Link to={to} className={buttonVariants({ variant, size })}>
      {children}
    </Link>
  );
}

/** A private image, fetched only when the administrator asks for it (access may be audited). */
export function PrivateImage({ url, alt }: { url: string; alt: string }) {
  const [opened, setOpened] = useState(false);
  const image = useQuery({
    queryKey: ['admin-private-file', url],
    queryFn: ({ signal }) =>
      apiClient.get<Blob>(url, { responseType: 'blob', signal }).then(({ data }) => data),
    enabled: opened,
    retry: false,
    gcTime: 0,
    refetchOnWindowFocus: false,
  });
  if (!opened) {
    return (
      <Button size="sm" variant="outline" onClick={() => setOpened(true)}>
        Xem ảnh
      </Button>
    );
  }
  if (!image.data) {
    return <p className="text-sm">{image.isError ? 'Không thể tải ảnh.' : 'Đang tải ảnh…'}</p>;
  }
  return (
    <BlobImage blob={image.data} alt={alt} className="max-h-72 rounded-xl border object-contain" />
  );
}

/** All service categories (including inactive ones) for report and list filters. */
export function CategorySelect({
  id,
  value,
  onChange,
}: {
  id: string;
  value: string;
  onChange: (value: string) => void;
}) {
  const categories = useQuery({
    queryKey: serviceCategoryKeys.admin,
    queryFn: serviceCategoriesApi.listAll,
    staleTime: 60_000,
  });
  return (
    <NativeSelect id={id} value={value} onChange={(event) => onChange(event.target.value)}>
      <option value="">Tất cả danh mục</option>
      {categories.data?.map((category) => (
        <option key={category.id} value={category.id}>
          {category.name}
          {category.active ? '' : ' (ngừng)'}
        </option>
      ))}
    </NativeSelect>
  );
}
