import { Film, ImagePlus, RotateCcw, X } from 'lucide-react';
import { useId } from 'react';
import { BlobImage } from '@/components/BlobImage';
import {
  addAttachments,
  ATTACHMENT_RULES,
  isVideoFile,
} from '@/features/service-requests/lib/request-form';
import type { RequestAttachment } from '@/features/service-requests/types';
import { formatFileSize } from '@/features/worker-verification/lib/labels';

const accept = [...ATTACHMENT_RULES.imageTypes, ...ATTACHMENT_RULES.videoTypes].join(',');
const iconButton =
  'grid size-8 shrink-0 place-items-center rounded-full text-muted-foreground outline-none hover:bg-accent hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/40';

/**
 * Optional photos and one video of the problem. New files stay in the browser until the request
 * is submitted; in the edit form, existing attachments can be marked for removal.
 */
export function AttachmentPicker({
  files,
  onFilesChange,
  existing = [],
  removed = [],
  onToggleRemoved,
  error,
  onError,
}: {
  files: File[];
  onFilesChange: (files: File[]) => void;
  existing?: RequestAttachment[];
  removed?: number[];
  onToggleRemoved?: (id: number) => void;
  error?: string;
  onError: (message: string | undefined) => void;
}) {
  const id = useId();
  const kept = existing.filter((attachment) => !removed.includes(attachment.id));
  const total = kept.length + files.length;
  const hint = `${id}-hint`;

  return (
    <div className="grid gap-3">
      <div className="grid gap-1">
        <p className="text-sm font-semibold">
          Ảnh hoặc video <span className="font-normal text-muted-foreground">(không bắt buộc)</span>
        </p>
        <p id={hint} className="text-xs text-muted-foreground">
          Giúp thợ hình dung vấn đề. Tối đa {ATTACHMENT_RULES.maxFiles} tệp: ảnh JPG, PNG, WebP (≤ 5
          MB) và 1 video MP4, MOV, WebM (≤ 20 MB).
        </p>
      </div>
      {(existing.length > 0 || files.length > 0) && (
        <ul className="grid gap-2 sm:grid-cols-2">
          {existing.map((attachment) => {
            const isRemoved = removed.includes(attachment.id);
            return (
              <li
                key={`existing-${attachment.id}`}
                className="flex min-w-0 items-center gap-3 rounded-xl border bg-card p-2 text-sm"
              >
                <span className="grid size-12 shrink-0 place-items-center rounded-lg bg-secondary">
                  {attachment.mediaType === 'VIDEO' ? (
                    <Film className="size-5 text-primary" aria-hidden="true" />
                  ) : (
                    <ImagePlus className="size-5 text-primary" aria-hidden="true" />
                  )}
                </span>
                <span className="min-w-0 flex-1">
                  <span className={isRemoved ? 'block truncate line-through' : 'block truncate'}>
                    {attachment.originalFilename}
                  </span>
                  <span className="text-xs text-muted-foreground">
                    {isRemoved ? 'Sẽ bị xóa khi lưu' : formatFileSize(attachment.sizeBytes)}
                  </span>
                </span>
                <button
                  type="button"
                  className={iconButton}
                  aria-label={
                    isRemoved
                      ? `Giữ lại ${attachment.originalFilename}`
                      : `Xóa ${attachment.originalFilename}`
                  }
                  onClick={() => {
                    onError(undefined);
                    onToggleRemoved?.(attachment.id);
                  }}
                >
                  {isRemoved ? (
                    <RotateCcw className="size-4" aria-hidden="true" />
                  ) : (
                    <X className="size-4" aria-hidden="true" />
                  )}
                </button>
              </li>
            );
          })}
          {files.map((file, index) => (
            <li
              key={`${file.name}-${file.size}-${index}`}
              className="flex min-w-0 items-center gap-3 rounded-xl border bg-card p-2 text-sm"
            >
              <span className="grid size-12 shrink-0 place-items-center overflow-hidden rounded-lg bg-secondary">
                {isVideoFile(file) ? (
                  <Film className="size-5 text-primary" aria-hidden="true" />
                ) : (
                  <BlobImage blob={file} alt="" className="size-full object-cover" />
                )}
              </span>
              <span className="min-w-0 flex-1">
                <span className="block truncate">{file.name}</span>
                <span className="text-xs text-muted-foreground">{formatFileSize(file.size)}</span>
              </span>
              <button
                type="button"
                className={iconButton}
                aria-label={`Bỏ ${file.name}`}
                onClick={() => {
                  onError(undefined);
                  onFilesChange(files.filter((_, i) => i !== index));
                }}
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </li>
          ))}
        </ul>
      )}
      {total < ATTACHMENT_RULES.maxFiles && (
        <div className="w-fit has-[input:focus-visible]:rounded-full has-[input:focus-visible]:ring-[3px] has-[input:focus-visible]:ring-ring/40">
          <label
            htmlFor={id}
            className="inline-flex h-10 cursor-pointer items-center gap-2 rounded-full border bg-card px-4 text-sm font-semibold transition-colors hover:border-primary/30 hover:bg-accent"
          >
            <ImagePlus className="size-4" aria-hidden="true" />
            Thêm ảnh hoặc video
          </label>
          <input
            id={id}
            type="file"
            multiple
            accept={accept}
            className="sr-only"
            aria-invalid={error ? true : undefined}
            aria-describedby={error ? `${hint} ${id}-error` : hint}
            onChange={(event) => {
              const result = addAttachments(files, Array.from(event.target.files ?? []), {
                total: kept.length,
                videos: kept.filter(({ mediaType }) => mediaType === 'VIDEO').length,
              });
              onFilesChange(result.files);
              onError(result.error);
              event.target.value = '';
            }}
          />
        </div>
      )}
      {error && (
        <p id={`${id}-error`} role="alert" className="text-sm text-destructive">
          {error}
        </p>
      )}
    </div>
  );
}
