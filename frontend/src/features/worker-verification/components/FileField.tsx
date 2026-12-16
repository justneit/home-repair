import { FileText, ImageUp, X } from 'lucide-react';
import type { ReactNode } from 'react';
import { Label } from '@/components/ui/label';
import { BlobImage } from '@/components/BlobImage';
import { formatFileSize } from '@/features/worker-verification/lib/labels';
import { IMAGE_TYPES } from '@/features/worker-verification/schemas/worker-schemas';

interface FileFieldProps {
  id: string;
  label: string;
  description?: string;
  value: File | null;
  onChange: (file: File | null) => void;
  error?: string;
  /** Shown when nothing is selected, e.g. the file kept from a previous application. */
  emptyContent?: ReactNode;
}

/** Single image picker with preview. The native input stays focusable for keyboard users. */
export function FileField({
  id,
  label,
  description,
  value,
  onChange,
  error,
  emptyContent,
}: FileFieldProps) {
  const describedBy = [description && `${id}-hint`, error && `${id}-error`]
    .filter(Boolean)
    .join(' ');

  return (
    <div className="grid gap-2">
      <Label htmlFor={id}>{label}</Label>
      {description && (
        <p id={`${id}-hint`} className="text-xs text-muted-foreground">
          {description}
        </p>
      )}
      <div
        className={
          'flex items-center gap-3 rounded-xl border border-dashed bg-card p-3 transition-colors hover:border-primary/60 has-[input:focus-visible]:ring-[3px] has-[input:focus-visible]:ring-ring/40 ' +
          (error ? 'border-destructive' : 'border-input')
        }
      >
        <div className="grid size-16 shrink-0 place-items-center overflow-hidden rounded-lg bg-muted">
          {value ? (
            <BlobImage blob={value} alt={`Xem trước ${label}`} className="size-full object-cover" />
          ) : (
            <ImageUp className="size-6 text-muted-foreground" aria-hidden="true" />
          )}
        </div>
        <div className="min-w-0 flex-1 text-sm">
          {value ? (
            <>
              <p className="truncate font-medium">{value.name}</p>
              <p className="text-muted-foreground">{formatFileSize(value.size)}</p>
            </>
          ) : (
            (emptyContent ?? <p className="text-muted-foreground">Chưa chọn ảnh</p>)
          )}
        </div>
        <div className="flex shrink-0 items-center gap-1">
          <label
            htmlFor={id}
            className="inline-flex h-8 cursor-pointer items-center rounded-full border bg-card px-3.5 text-xs font-semibold transition-colors hover:border-primary/30 hover:bg-accent"
          >
            {value ? 'Đổi ảnh' : 'Chọn ảnh'}
          </label>
          {value && (
            <button
              type="button"
              onClick={() => onChange(null)}
              aria-label={`Bỏ chọn ${label}`}
              className="grid size-8 place-items-center rounded-full text-muted-foreground outline-none hover:bg-accent hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/40"
            >
              <X className="size-4" aria-hidden="true" />
            </button>
          )}
        </div>
        <input
          id={id}
          type="file"
          accept={IMAGE_TYPES.join(',')}
          className="sr-only"
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy || undefined}
          onChange={(event) => {
            onChange(event.target.files?.[0] ?? null);
            event.target.value = '';
          }}
        />
      </div>
      {error && (
        <p id={`${id}-error`} className="text-sm text-destructive">
          {error}
        </p>
      )}
    </div>
  );
}

/** Multiple optional files (images or PDF), listed with remove buttons. */
export function CertificatesField({
  id,
  value,
  onChange,
  error,
  accept,
  max,
  emptyContent,
}: {
  id: string;
  value: File[];
  onChange: (files: File[]) => void;
  error?: string;
  accept: string;
  max: number;
  emptyContent?: ReactNode;
}) {
  return (
    <div className="grid gap-2">
      <Label htmlFor={id}>Chứng chỉ nghề (không bắt buộc)</Label>
      <p id={`${id}-hint`} className="text-xs text-muted-foreground">
        Tối đa {max} tệp ảnh hoặc PDF, mỗi tệp tối đa 5 MB.
      </p>
      {value.length > 0 ? (
        <ul className="grid gap-2">
          {value.map((file, index) => (
            <li
              key={`${file.name}-${index}`}
              className="flex items-center gap-3 rounded-lg border bg-card px-3 py-2 text-sm"
            >
              <FileText className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
              <span className="min-w-0 flex-1 truncate">{file.name}</span>
              <span className="text-muted-foreground">{formatFileSize(file.size)}</span>
              <button
                type="button"
                onClick={() => onChange(value.filter((_, i) => i !== index))}
                aria-label={`Xóa ${file.name}`}
                className="grid size-7 place-items-center rounded-full text-muted-foreground outline-none hover:bg-accent hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/40"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </li>
          ))}
        </ul>
      ) : (
        emptyContent
      )}
      {value.length < max && (
        <div className="w-fit has-[input:focus-visible]:rounded-full has-[input:focus-visible]:ring-[3px] has-[input:focus-visible]:ring-ring/40">
          <label
            htmlFor={id}
            className="inline-flex h-9 cursor-pointer items-center gap-2 rounded-full border bg-card px-4 text-sm font-semibold transition-colors hover:border-primary/30 hover:bg-accent"
          >
            <ImageUp className="size-4" aria-hidden="true" />
            Thêm chứng chỉ
          </label>
          <input
            id={id}
            type="file"
            multiple
            accept={accept}
            className="sr-only"
            aria-invalid={error ? true : undefined}
            aria-describedby={error ? `${id}-hint ${id}-error` : `${id}-hint`}
            onChange={(event) => {
              const added = Array.from(event.target.files ?? []);
              onChange([...value, ...added]);
              event.target.value = '';
            }}
          />
        </div>
      )}
      {error && (
        <p id={`${id}-error`} className="text-sm text-destructive">
          {error}
        </p>
      )}
    </div>
  );
}
