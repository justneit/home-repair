import { useEffect, useId, useRef, type ReactNode } from 'react';
import { Button } from '@/components/ui/button';
import { AccountFeedback } from '@/features/customer/components/AccountFeedback';

export function ConfirmDialog({
  title,
  detail,
  action,
  pending,
  pendingLabel = 'Đang xóa…',
  cancelLabel = 'Hủy',
  actionVariant = 'destructive',
  error,
  onCancel,
  onConfirm,
  children,
}: {
  title: string;
  detail: string;
  action: string;
  pending: boolean;
  pendingLabel?: string;
  cancelLabel?: string;
  /** Use `default` for confirming a positive action (e.g. choosing a worker). */
  actionVariant?: 'destructive' | 'default';
  error: unknown;
  onCancel: () => void;
  onConfirm: () => void;
  /** Extra content between the description and the buttons, e.g. a reason field. */
  children?: ReactNode;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const heading = useId();
  const description = useId();
  useEffect(() => {
    const element = dialog.current;
    element?.showModal();
    return () => element?.close();
  }, []);
  return (
    <dialog
      ref={dialog}
      aria-labelledby={heading}
      aria-describedby={description}
      onCancel={(event) => {
        event.preventDefault();
        if (!pending) onCancel();
      }}
      className="m-auto w-[calc(100%-2rem)] max-w-md rounded-3xl border bg-card p-6 text-card-foreground backdrop:bg-foreground/50"
    >
      <div className="grid gap-4">
        <h2 id={heading} className="text-xl font-bold">
          {title}
        </h2>
        <p id={description} className="text-sm text-muted-foreground">
          {detail}
        </p>
        {children}
        <AccountFeedback error={error} />
        <div className="flex flex-wrap justify-end gap-2">
          <Button variant="outline" onClick={onCancel} disabled={pending}>
            {cancelLabel}
          </Button>
          <Button variant={actionVariant} onClick={onConfirm} disabled={pending}>
            {pending ? pendingLabel : action}
          </Button>
        </div>
      </div>
    </dialog>
  );
}
