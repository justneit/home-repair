import { useId, useState, type FormEvent, type ReactNode } from 'react';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { financeError, money, parseAmount } from '@/features/finance/labels';
import type { ProviderMode } from '@/features/finance/types';

type Tone = 'default' | 'success' | 'warning' | 'destructive' | 'info' | 'muted';

export function StatusBadge({ label, tone }: { label: string; tone: Tone }) {
  return <Badge variant={tone}>{label}</Badge>;
}

/** Makes clear that no real money moves in the mock provider. */
export function ProviderBadge({ mode }: { mode: ProviderMode | null | undefined }) {
  if (!mode) return null;
  return mode === 'SANDBOX' ? (
    <Badge variant="info">VNPay Sandbox (thử nghiệm)</Badge>
  ) : (
    <Badge variant="warning">Cổng mô phỏng – không phải tiền thật</Badge>
  );
}

export function MoneyLine({
  label,
  value,
  strong,
  signed,
  hint,
}: {
  label: ReactNode;
  value: number;
  strong?: boolean;
  signed?: boolean;
  hint?: ReactNode;
}) {
  return (
    <div
      className={
        strong
          ? 'flex items-baseline justify-between gap-3 border-t pt-2'
          : 'flex items-baseline justify-between gap-3'
      }
    >
      <dt className={strong ? 'font-semibold' : 'text-muted-foreground'}>
        {label}
        {hint && <span className="block text-xs font-normal text-muted-foreground">{hint}</span>}
      </dt>
      <dd className={strong ? 'text-lg font-bold tabular-nums' : 'font-semibold tabular-nums'}>
        {money(value, signed)}
      </dd>
    </div>
  );
}

export function ErrorText({ error }: { error: unknown }) {
  if (!error) return null;
  return (
    <p role="alert" className="text-sm font-medium text-destructive-strong">
      {financeError(error)}
    </p>
  );
}

/** Inline form with a mandatory written reason (10–500 characters, the server rule). */
export function ReasonForm({
  label,
  submitLabel,
  placeholder,
  pending,
  error,
  variant = 'default',
  min = 10,
  onCancel,
  onSubmit,
  children,
}: {
  label: string;
  submitLabel: string;
  placeholder?: string;
  pending: boolean;
  error: unknown;
  variant?: 'default' | 'destructive' | 'outline';
  min?: number;
  onCancel?: () => void;
  onSubmit: (reason: string) => void;
  children?: ReactNode;
}) {
  const id = useId();
  const [reason, setReason] = useState('');
  const [invalid, setInvalid] = useState('');
  function submit(event: FormEvent) {
    event.preventDefault();
    const text = reason.trim();
    if (text.length < min || text.length > 500) {
      setInvalid(`Vui lòng nhập ${min}–500 ký tự.`);
      return;
    }
    setInvalid('');
    if (!pending) onSubmit(text);
  }
  return (
    <form onSubmit={submit} className="grid gap-3 rounded-xl border bg-background p-3" noValidate>
      {children}
      <div className="grid gap-1.5">
        <Label htmlFor={id}>{label}</Label>
        <Textarea
          id={id}
          value={reason}
          placeholder={placeholder}
          maxLength={500}
          aria-invalid={invalid ? true : undefined}
          aria-describedby={invalid ? `${id}-error` : undefined}
          onChange={(event) => setReason(event.target.value)}
        />
        {invalid && (
          <p id={`${id}-error`} className="text-sm text-destructive-strong">
            {invalid}
          </p>
        )}
      </div>
      <ErrorText error={error} />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant={variant} disabled={pending}>
          {pending ? 'Đang gửi…' : submitLabel}
        </Button>
        {onCancel && (
          <Button type="button" variant="ghost" onClick={onCancel}>
            Quay lại
          </Button>
        )}
      </div>
    </form>
  );
}

/** Integer VND amount input with a formatted preview. */
export function AmountForm({
  label,
  submitLabel,
  initial,
  min,
  max,
  hint,
  pending,
  error,
  onCancel,
  onSubmit,
}: {
  label: string;
  submitLabel: string;
  initial?: number;
  min?: number;
  max?: number;
  hint?: ReactNode;
  pending: boolean;
  error: unknown;
  onCancel?: () => void;
  onSubmit: (amount: number) => void;
}) {
  const id = useId();
  const [text, setText] = useState(initial ? String(initial) : '');
  const [invalid, setInvalid] = useState('');
  const amount = parseAmount(text);
  function submit(event: FormEvent) {
    event.preventDefault();
    if (!Number.isFinite(amount) || amount <= 0) {
      setInvalid('Nhập số tiền là số nguyên (đồng).');
      return;
    }
    if (min !== undefined && amount < min) {
      setInvalid(`Tối thiểu ${money(min)}.`);
      return;
    }
    if (max !== undefined && amount > max) {
      setInvalid(`Tối đa ${money(max)}.`);
      return;
    }
    setInvalid('');
    if (!pending) onSubmit(amount);
  }
  return (
    <form onSubmit={submit} className="grid gap-3 rounded-xl border bg-background p-3" noValidate>
      <div className="grid gap-1.5">
        <Label htmlFor={id}>{label}</Label>
        <Input
          id={id}
          inputMode="numeric"
          autoComplete="off"
          value={text}
          aria-invalid={invalid ? true : undefined}
          aria-describedby={`${id}-hint`}
          onChange={(event) => setText(event.target.value)}
        />
        <p id={`${id}-hint`} className="text-xs text-muted-foreground">
          {Number.isFinite(amount) && amount > 0 ? `= ${money(amount)}` : 'Đơn vị: đồng'}
          {hint && <> · {hint}</>}
        </p>
        {invalid && <p className="text-sm text-destructive-strong">{invalid}</p>}
      </div>
      <ErrorText error={error} />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" disabled={pending}>
          {pending ? 'Đang gửi…' : submitLabel}
        </Button>
        {onCancel && (
          <Button type="button" variant="ghost" onClick={onCancel}>
            Quay lại
          </Button>
        )}
      </div>
    </form>
  );
}

/** Responsive data list: a table on md+, stacked cards on small screens. */
export function DataTable<T>({
  rows,
  columns,
  rowKey,
  empty,
}: {
  rows: T[];
  columns: { header: string; cell: (row: T) => ReactNode; align?: 'right' }[];
  rowKey: (row: T) => string | number;
  empty: string;
}) {
  if (rows.length === 0) {
    return <p className="rounded-2xl border bg-card p-4 text-sm text-muted-foreground">{empty}</p>;
  }
  return (
    <div className="rounded-2xl border bg-card">
      <table className="hidden w-full text-sm md:table">
        <thead>
          <tr className="bg-background text-xs tracking-wide text-muted-foreground uppercase">
            {columns.map((column) => (
              <th
                key={column.header}
                scope="col"
                className={`px-4 py-3 font-semibold first:rounded-tl-2xl last:rounded-tr-2xl ${column.align === 'right' ? 'text-right' : 'text-left'}`}
              >
                {column.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y">
          {rows.map((row) => (
            <tr key={rowKey(row)} className="hover:bg-accent/60">
              {columns.map((column) => (
                <td
                  key={column.header}
                  className={`px-4 py-3 align-top ${column.align === 'right' ? 'text-right tabular-nums' : ''}`}
                >
                  {column.cell(row)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
      <ul className="divide-y md:hidden">
        {rows.map((row) => (
          <li key={rowKey(row)} className="grid gap-1.5 p-4 text-sm">
            {columns.map((column) => (
              <div key={column.header} className="flex items-start justify-between gap-3">
                <span className="text-muted-foreground">{column.header}</span>
                <span className="text-right">{column.cell(row)}</span>
              </div>
            ))}
          </li>
        ))}
      </ul>
    </div>
  );
}
