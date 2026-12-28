import { useId, useState, type FormEvent } from 'react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { getApiError } from '@/features/auth/lib/error-messages';
import type { AdjustmentPayload, BookingPrice } from '@/features/bookings/types';
import { AccountFeedback } from '@/features/customer/components/AccountFeedback';
import { formatMoney } from '@/features/service-requests/lib/labels';

const MAX = 500_000_000;

function parseAmount(value: string) {
  const digits = value.replace(/\D/gu, '');
  return digits ? Number(digits) : Number.NaN;
}

/**
 * Proposes revised labor and material costs after the inspection. Nothing changes until the
 * customer approves; work cannot start or continue on the new scope meanwhile.
 */
export function AdjustmentForm({
  price,
  pending,
  error,
  onCancel,
  onSubmit,
}: {
  price: BookingPrice;
  pending: boolean;
  error: unknown;
  onCancel: () => void;
  onSubmit: (payload: AdjustmentPayload) => void;
}) {
  const id = useId();
  const [labor, setLabor] = useState(String(price.laborCost));
  const [material, setMaterial] = useState(String(price.materialCost));
  const [evidence, setEvidence] = useState<File>();
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const shown = { ...(getApiError(error)?.fieldErrors ?? {}), ...errors };
  const laborValue = parseAmount(labor);
  const materialValue = parseAmount(material);
  const total =
    Number.isFinite(laborValue) && Number.isFinite(materialValue)
      ? laborValue + materialValue
      : null;

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const next: Record<string, string> = {};
    if (!Number.isFinite(laborValue) || laborValue < 10_000 || laborValue > MAX)
      next.laborCost = 'Tiền công từ 10.000 ₫ đến 500.000.000 ₫.';
    if (!Number.isFinite(materialValue) || materialValue > MAX)
      next.materialCost = 'Nhập chi phí vật tư (0 nếu không có), tối đa 500.000.000 ₫.';
    if (laborValue === price.laborCost && materialValue === price.materialCost)
      next.laborCost = 'Giá đề xuất trùng với giá đang áp dụng.';
    const text = reason.trim();
    if (text.length < 10 || text.length > 1000)
      next.reason = 'Giải thích lý do điều chỉnh (10–1000 ký tự).';
    if (total !== null && total > price.total && !evidence)
      next.evidence = 'Cần ảnh hiện trạng khi tăng giá.';
    setErrors(next);
    if (Object.keys(next).length === 0 && !pending) {
      onSubmit({ evidence, laborCost: laborValue, materialCost: materialValue, reason: text });
    }
  }

  const field = (name: string) => ({
    'aria-invalid': shown[name] ? true : undefined,
    'aria-describedby': shown[name] ? `${id}-${name}-error` : undefined,
  });

  return (
    <form
      noValidate
      onSubmit={submit}
      aria-labelledby={`${id}-title`}
      className="grid gap-4 rounded-2xl border bg-card p-4 sm:p-5"
    >
      <div className="grid gap-1">
        <h3 id={`${id}-title`} className="text-lg font-bold">
          Đề xuất điều chỉnh giá
        </h3>
        <p className="text-sm text-muted-foreground">
          Giá hiện tại {formatMoney(price.total)}. Giá mới chỉ áp dụng khi khách hàng đồng ý; trong
          lúc chờ, bạn không làm thêm phần việc ngoài báo giá.
        </p>
      </div>
      <div className="grid gap-3 sm:grid-cols-2">
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-labor`}>Tiền công mới (₫)</Label>
          <Input
            id={`${id}-labor`}
            inputMode="numeric"
            value={labor}
            onChange={(event) => setLabor(event.target.value)}
            {...field('laborCost')}
          />
          <FieldError id={`${id}-laborCost-error`} message={shown.laborCost} />
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={`${id}-material`}>Vật tư, linh kiện mới (₫)</Label>
          <Input
            id={`${id}-material`}
            inputMode="numeric"
            value={material}
            onChange={(event) => setMaterial(event.target.value)}
            {...field('materialCost')}
          />
          <FieldError id={`${id}-materialCost-error`} message={shown.materialCost} />
        </div>
      </div>
      {total !== null && (
        <p className="text-sm" aria-live="polite">
          Tổng mới: <strong>{formatMoney(total)}</strong> ({total >= price.total ? '+' : '−'}
          {formatMoney(Math.abs(total - price.total))} so với hiện tại)
        </p>
      )}
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-reason`}>Lý do điều chỉnh</Label>
        <Textarea
          id={`${id}-reason`}
          rows={3}
          maxLength={1000}
          value={reason}
          placeholder="Ví dụ: Ống nước bị nứt thêm một đoạn trong tường, cần thay 2 m ống."
          onChange={(event) => setReason(event.target.value)}
          {...field('reason')}
        />
        <FieldError id={`${id}-reason-error`} message={shown.reason} />
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-evidence`}>
          Ảnh hiện trạng (bắt buộc khi tăng giá, tối đa 5 MB)
        </Label>
        <Input
          type="file"
          accept="image/jpeg,image/png,image/webp"
          id={`${id}-evidence`}
          onChange={(event) => setEvidence(event.target.files?.[0])}
          {...field('evidence')}
        />
        <FieldError id={`${id}-evidence-error`} message={shown.evidence} />
      </div>
      {error && !getApiError(error)?.fieldErrors ? <AccountFeedback error={error} /> : null}
      <div className="flex flex-wrap justify-end gap-2">
        <Button type="button" variant="outline" onClick={onCancel} disabled={pending}>
          Hủy
        </Button>
        <Button type="submit" disabled={pending}>
          {pending ? 'Đang gửi…' : 'Gửi đề xuất cho khách'}
        </Button>
      </div>
    </form>
  );
}

export function FieldError({ id, message }: { id: string; message?: string }) {
  if (!message) return null;
  return (
    <p id={id} className="text-sm text-destructive">
      {message}
    </p>
  );
}
