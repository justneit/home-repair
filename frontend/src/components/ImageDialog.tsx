import { useEffect, useRef } from 'react';
import { X } from 'lucide-react';
import { BlobImage } from '@/components/BlobImage';
import { Button } from '@/components/ui/button';

/**
 * Shows an image over the whole page. The native modal dialog traps the focus, closes on Escape
 * and returns the focus to the element that opened it.
 */
export function ImageDialog({
  blob,
  label,
  onClose,
}: {
  blob: Blob;
  label: string;
  onClose: () => void;
}) {
  const ref = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const dialog = ref.current;
    if (dialog && !dialog.open) dialog.showModal();
    const root = document.documentElement;
    const overflow = root.style.overflow;
    root.style.overflow = 'hidden';
    return () => {
      root.style.overflow = overflow;
    };
  }, []);

  const close = () => ref.current?.close();

  return (
    <dialog
      ref={ref}
      aria-label={label}
      onClose={onClose}
      onClick={(event) => {
        if (!(event.target instanceof HTMLImageElement)) close();
      }}
      className="m-0 h-dvh max-h-none w-screen max-w-none bg-foreground/90 p-4 sm:p-6"
    >
      <div className="flex h-full flex-col gap-3">
        <div className="flex items-center justify-between gap-3">
          <p className="min-w-0 truncate font-medium text-background">{label}</p>
          <Button type="button" size="sm" variant="outline">
            <X aria-hidden="true" />
            Đóng
          </Button>
        </div>
        <div className="grid min-h-0 flex-1 grid-cols-1 grid-rows-1 place-items-center">
          <BlobImage blob={blob} alt={label} className="max-h-full max-w-full rounded-lg" />
        </div>
      </div>
    </dialog>
  );
}
