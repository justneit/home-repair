import { AlertCircle, CheckCircle2, Loader2 } from 'lucide-react';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { getErrorMessage } from '@/features/auth/lib/error-messages';

export function AccountFeedback({
  error,
  message,
  retry,
}: {
  error?: unknown;
  message?: string;
  retry?: () => void;
}) {
  if (error) {
    return (
      <Alert variant="destructive" role="alert">
        <AlertCircle aria-hidden="true" />
        <div className="grid justify-items-start gap-2">
          <p>{message || getErrorMessage(error)}</p>
          {retry && (
            <Button variant="outline" onClick={retry}>
              Thử lại
            </Button>
          )}
        </div>
      </Alert>
    );
  }
  if (!message) return null;
  return (
    <Alert variant="success" role="status">
      <CheckCircle2 aria-hidden="true" />
      <p>{message}</p>
    </Alert>
  );
}

export function AccountLoading({ children }: { children: string }) {
  return (
    <p role="status" className="flex items-center gap-2 text-sm text-muted-foreground">
      <Loader2 className="size-4 motion-safe:animate-spin" aria-hidden="true" />
      {children}
    </p>
  );
}
