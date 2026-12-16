import { Loader2 } from 'lucide-react';

export function FullPageLoader() {
  return (
    <div className="grid min-h-svh place-items-center" role="status" aria-live="polite">
      <Loader2 className="size-8 animate-spin text-primary" aria-hidden="true" />
      <span className="sr-only">Đang tải...</span>
    </div>
  );
}
