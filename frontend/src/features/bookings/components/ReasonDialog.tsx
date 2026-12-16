import { useId, useState, type ReactNode } from 'react';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import { cn } from '@/lib/utils';

/**
 * Confirmation with a written reason. `required` reasons need 5–500 characters (the server rule);
 * optional ones are sent as `null` when empty.
 */
export function ReasonDialog({
  title,
  detail,
  action,
  pendingLabel = 'Đang gửi…',
  label = 'Lý do',
  placeholder = 'Mô tả ngắn gọn để bên kia hiểu rõ',
  quickReasons = [],
  required = true,
  actionVariant = 'destructive',
  pending,
  error,
  onClose,
  onSubmit,
  children,
}: {
  title: string;
  detail: string;
  action: string;
  pendingLabel?: string;
  label?: string;
  placeholder?: string;
  quickReasons?: string[];
  required?: boolean;
  actionVariant?: 'destructive' | 'default';
  pending: boolean;
  error: unknown;
  onClose: () => void;
  onSubmit: (reason: string | null) => void;
  children?: ReactNode;
}) {
  const id = useId();
  const [reason, setReason] = useState('');
  const [invalid, setInvalid] = useState('');

  return (
    <ConfirmDialog
      title={title}
      detail={detail}
      action={action}
      pendingLabel={pendingLabel}
      cancelLabel="Quay lại"
      actionVariant={actionVariant}
      pending={pending}
      error={error}
      onCancel={onClose}
      onConfirm={() => {
        const text = reason.trim();
        if (required && text.length < 5) {
          setInvalid('Vui lòng nhập lý do (ít nhất 5 ký tự).');
          return;
        }
        if (!pending) onSubmit(text || null);
      }}
    >
      {children}
      <div className="grid gap-2">
        <Label htmlFor={id}>
          {label}
          {!required && (
            <span className="font-normal text-muted-foreground"> (không bắt buộc)</span>
          )}
        </Label>
        {quickReasons.length > 0 && (
          <div className="flex flex-wrap gap-2">
            {quickReasons.map((quick) => (
              <button
                key={quick}
                type="button"
                aria-pressed={reason === quick}
                onClick={() => {
                  setReason(quick);
                  setInvalid('');
                }}
                className={cn(
                  'min-h-9 rounded-full border px-3 text-xs font-semibold outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40',
                  reason === quick
                    ? 'border-primary bg-highlight text-highlight-foreground'
                    : 'bg-card',
                )}
              >
                {quick}
              </button>
            ))}
          </div>
        )}
        <Textarea
          id={id}
          rows={3}
          maxLength={500}
          value={reason}
          aria-invalid={invalid ? true : undefined}
          aria-describedby={invalid ? `${id}-error` : undefined}
          placeholder={placeholder}
          onChange={(event) => {
            setReason(event.target.value);
            setInvalid('');
          }}
        />
        {invalid && (
          <p id={`${id}-error`} className="text-sm text-destructive">
            {invalid}
          </p>
        )}
      </div>
    </ConfirmDialog>
  );
}
