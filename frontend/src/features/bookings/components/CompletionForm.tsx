import { ImagePlus, X } from 'lucide-react';
import { useId, useState, type FormEvent } from 'react';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { getApiError } from '@/features/auth/lib/error-messages';
import { FieldError } from '@/features/bookings/components/AdjustmentForm';
import type { BookingPrice, CompletionPayload } from '@/features/bookings/types';
import { AccountFeedback } from '@/features/customer/components/AccountFeedback';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import { formatMoney } from '@/features/service-requests/lib/labels';

const MAX_PHOTOS = 6;
const MAX_BYTES = 5 * 1024 * 1024;
const TYPES = ['image/jpeg', 'image/png', 'image/webp'];

export interface CompletionSubmission {
  data: CompletionPayload;
  beforePhotos: File[];
  afterPhotos: File[];
}

/** The repair report: work done, notes, warranty and optional before/after photos. */
export function CompletionForm({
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
  onSubmit: (submission: CompletionSubmission) => void;
}) {
  const id = useId();
  const [workSummary, setWorkSummary] = useState('');
  const [notes, setNotes] = useState('');
  const [warrantyInfo, setWarrantyInfo] = useState('');
  const [beforePhotos, setBeforePhotos] = useState<File[]>([]);
  const [afterPhotos, setAfterPhotos] = useState<File[]>([]);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [confirming, setConfirming] = useState(false);
  const serverErrors = getApiError(error)?.fieldErrors;
  const shown = { ...(serverErrors ?? {}), ...errors };

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const next: Record<string, string> = {};
    const summary = workSummary.trim();
    if (summary.length < 20 || summary.length > 2000)
      next.workSummary = 'Mô tả công việc đã làm (20–2000 ký tự).';
    if (notes.trim().length > 1000) next.notes = 'Ghi chú tối đa 1000 ký tự.';
    if (warrantyInfo.trim().length > 500) next.warrantyInfo = 'Bảo hành tối đa 500 ký tự.';
    setErrors(next);
    if (Object.keys(next).length === 0) setConfirming(true);
  }

  return (
    <form
      noValidate
      onSubmit={submit}
      aria-labelledby={`${id}-title`}
      className="grid gap-4 rounded-2xl border bg-card p-4 sm:p-5"
    >
      <div className="grid gap-1">
        <h3 id={`${id}-title`} className="text-lg font-bold">
          Gửi kết quả sửa chữa
        </h3>
        <p className="text-sm text-muted-foreground">
          Chi phí cuối cùng theo giá đã duyệt: <strong>{formatMoney(price.total)}</strong> (tiền
          công {formatMoney(price.laborCost)}, vật tư {formatMoney(price.materialCost)}). Muốn đổi
          giá, hãy gửi đề xuất điều chỉnh trước.
        </p>
      </div>
      <TextField
        id={`${id}-summary`}
        label="Công việc đã thực hiện"
        value={workSummary}
        onChange={setWorkSummary}
        maxLength={2000}
        rows={4}
        placeholder="Ví dụ: Đã thay ron và siết lại đầu nối, chạy thử 15 phút không còn rò rỉ."
        error={shown.workSummary}
      />
      <TextField
        id={`${id}-notes`}
        label="Ghi chú cho khách hàng"
        optional
        value={notes}
        onChange={setNotes}
        maxLength={1000}
        rows={2}
        placeholder="Lưu ý sử dụng, việc cần theo dõi thêm…"
        error={shown.notes}
      />
      <TextField
        id={`${id}-warranty`}
        label="Bảo hành"
        optional
        value={warrantyInfo}
        onChange={setWarrantyInfo}
        maxLength={500}
        rows={2}
        placeholder="Ví dụ: Bảo hành 3 tháng cho phần ống đã thay."
        error={shown.warrantyInfo}
      />
      <div className="grid gap-4 sm:grid-cols-2">
        <PhotoPicker
          id={`${id}-before`}
          label="Ảnh trước khi sửa"
          files={beforePhotos}
          onChange={setBeforePhotos}
          error={shown.beforePhotos}
        />
        <PhotoPicker
          id={`${id}-after`}
          label="Ảnh sau khi sửa"
          files={afterPhotos}
          onChange={setAfterPhotos}
          error={shown.afterPhotos}
        />
      </div>
      {error && !serverErrors ? <AccountFeedback error={error} /> : null}
      <div className="flex flex-wrap justify-end gap-2">
        <Button type="button" variant="outline" onClick={onCancel} disabled={pending}>
          Hủy
        </Button>
        <Button type="submit" disabled={pending}>
          {pending ? 'Đang gửi…' : 'Gửi kết quả'}
        </Button>
      </div>
      {confirming && (
        <ConfirmDialog
          title="Gửi kết quả cho khách hàng?"
          detail={`Khách hàng sẽ kiểm tra và xác nhận hoàn thành với tổng chi phí ${formatMoney(
            price.total,
          )}. Ảnh được lưu riêng tư, chỉ bạn và khách hàng xem được.`}
          action="Gửi kết quả"
          actionVariant="default"
          pendingLabel="Đang gửi…"
          cancelLabel="Xem lại"
          pending={pending}
          error={null}
          onCancel={() => setConfirming(false)}
          onConfirm={() => {
            if (pending) return;
            setConfirming(false);
            onSubmit({
              data: {
                workSummary: workSummary.trim(),
                notes: notes.trim() || null,
                warrantyInfo: warrantyInfo.trim() || null,
              },
              beforePhotos,
              afterPhotos,
            });
          }}
        />
      )}
    </form>
  );
}

function TextField({
  id,
  label,
  optional,
  value,
  onChange,
  maxLength,
  rows,
  placeholder,
  error,
}: {
  id: string;
  label: string;
  optional?: boolean;
  value: string;
  onChange: (value: string) => void;
  maxLength: number;
  rows: number;
  placeholder: string;
  error?: string;
}) {
  return (
    <div className="grid gap-1.5">
      <Label htmlFor={id}>
        {label}
        {optional && <span className="font-normal text-muted-foreground"> (không bắt buộc)</span>}
      </Label>
      <Textarea
        id={id}
        rows={rows}
        maxLength={maxLength}
        value={value}
        placeholder={placeholder}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${id}-error` : undefined}
        onChange={(event) => onChange(event.target.value)}
      />
      <FieldError id={`${id}-error`} message={error} />
    </div>
  );
}

function PhotoPicker({
  id,
  label,
  files,
  onChange,
  error,
}: {
  id: string;
  label: string;
  files: File[];
  onChange: (files: File[]) => void;
  error?: string;
}) {
  const [problem, setProblem] = useState('');
  const message = problem || error;
  return (
    <fieldset className="grid content-start gap-2">
      <legend className="mb-1.5 text-sm font-semibold">
        {label} <span className="font-normal text-muted-foreground">(tối đa {MAX_PHOTOS})</span>
      </legend>
      {files.length > 0 && (
        <ul className="grid gap-1 text-sm">
          {files.map((file, index) => (
            <li
              key={`${file.name}-${index}`}
              className="flex items-center justify-between gap-2 rounded-lg border px-3 py-1.5"
            >
              <span className="truncate">{file.name}</span>
              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="size-8"
                aria-label={`Bỏ ảnh ${file.name}`}
                onClick={() => onChange(files.filter((_, other) => other !== index))}
              >
                <X aria-hidden="true" />
              </Button>
            </li>
          ))}
        </ul>
      )}
      {files.length < MAX_PHOTOS && (
        <label
          htmlFor={id}
          className="flex min-h-11 cursor-pointer items-center justify-center gap-2 rounded-xl border border-dashed px-3 text-sm font-semibold hover:border-primary/40 has-focus-visible:ring-[3px] has-focus-visible:ring-ring/40"
        >
          <ImagePlus className="size-4" aria-hidden="true" /> Thêm ảnh
          <span className="sr-only"> ({label.toLowerCase()})</span>
          <input
            id={id}
            type="file"
            multiple
            accept={TYPES.join(',')}
            className="sr-only"
            aria-describedby={message ? `${id}-error` : undefined}
            onChange={(event) => {
              const picked = Array.from(event.target.files ?? []);
              event.target.value = '';
              const invalid = picked.find(
                (file) => !TYPES.includes(file.type) || file.size > MAX_BYTES,
              );
              if (invalid) {
                setProblem('Chỉ nhận ảnh JPG, PNG hoặc WEBP, tối đa 5 MB mỗi ảnh.');
                return;
              }
              const next = [...files, ...picked];
              setProblem(next.length > MAX_PHOTOS ? `Tối đa ${MAX_PHOTOS} ảnh.` : '');
              onChange(next.slice(0, MAX_PHOTOS));
            }}
          />
        </label>
      )}
      <FieldError id={`${id}-error`} message={message} />
    </fieldset>
  );
}
