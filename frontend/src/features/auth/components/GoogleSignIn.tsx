import { useMutation } from '@tanstack/react-query';
import { AlertCircle, Loader2 } from 'lucide-react';
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { authApi } from '@/features/auth/api/auth-api';
import { FormField } from '@/features/auth/components/FormField';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { getApiError, getErrorMessage } from '@/features/auth/lib/error-messages';
import { renderGoogleButton, type GoogleButtonText } from '@/features/auth/lib/google-identity';
import { isValidVietnamesePhone } from '@/features/auth/schemas/auth-schemas';
import type { AuthResponse } from '@/features/auth/types/auth';

interface PendingRegistration {
  idToken: string;
  email: string;
  fullName?: string;
}

/**
 * "Sign in with Google" for customers. Existing customers are signed in; a first-time Google user
 * completes the account with a phone number. Hidden when VITE_GOOGLE_CLIENT_ID is not set.
 */
export function GoogleSignIn({ text = 'signin_with' }: { text?: GoogleButtonText }) {
  const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID;
  const { startSession } = useAuth();
  const [pending, setPending] = useState<PendingRegistration | null>(null);

  const login = useMutation({
    mutationFn: authApi.googleLogin,
    onSuccess: (response, idToken) => {
      if (response.result === 'SIGNED_IN') {
        // The auth state changes and GuestRoute redirects to the customer's page.
        startSession(response.auth);
      } else {
        setPending({ idToken, email: response.email, fullName: response.fullName });
      }
    },
  });

  if (!clientId) return null;

  return (
    <div className="grid grid-cols-1 gap-4">
      <div className="flex items-center gap-3 text-xs text-muted-foreground uppercase">
        <span className="h-px flex-1 bg-border" />
        hoặc
        <span className="h-px flex-1 bg-border" />
      </div>
      {pending ? (
        <CompleteGoogleRegistration
          pending={pending}
          onCancel={() => setPending(null)}
          onRegistered={startSession}
        />
      ) : (
        <>
          <GoogleButton clientId={clientId} text={text} onCredential={(t) => login.mutate(t)} />
          {login.isPending && (
            <p
              className="flex items-center justify-center gap-2 text-sm text-muted-foreground"
              role="status"
            >
              <Loader2 className="size-4 animate-spin" aria-hidden="true" />
              Đang đăng nhập bằng Google...
            </p>
          )}
          {login.isError && (
            <Alert variant="destructive" role="alert">
              <AlertCircle aria-hidden="true" />
              <p>{getErrorMessage(login.error)}</p>
            </Alert>
          )}
        </>
      )}
    </div>
  );
}

function GoogleButton({
  clientId,
  text,
  onCredential,
}: {
  clientId: string;
  text: GoogleButtonText;
  onCredential: (credential: string) => void;
}) {
  const ref = useRef<HTMLDivElement>(null);
  const callback = useRef(onCredential);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    callback.current = onCredential;
  });

  useEffect(() => {
    const element = ref.current;
    if (!element) return;
    // Google's iframe uses the container width measured at render time.
    let width = 0;
    function render(container: HTMLDivElement) {
      width = container.clientWidth;
      renderGoogleButton(container, clientId, text, (credential) =>
        callback.current(credential),
      ).catch(() => setFailed(true));
    }
    render(element);
    if (!window.ResizeObserver) return;
    const observer = new ResizeObserver(() => {
      if (element.clientWidth !== width) render(element);
    });
    observer.observe(element);
    return () => observer.disconnect();
  }, [clientId, text]);

  if (failed) {
    return (
      <p className="text-center text-sm text-muted-foreground">
        Không tải được nút đăng nhập Google. Vui lòng kiểm tra kết nối mạng.
      </p>
    );
  }
  return <div ref={ref} className="flex min-h-11 justify-center" />;
}

function CompleteGoogleRegistration({
  pending,
  onCancel,
  onRegistered,
}: {
  pending: PendingRegistration;
  onCancel: () => void;
  onRegistered: (response: AuthResponse) => void;
}) {
  const [fullName, setFullName] = useState(pending.fullName ?? '');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [errors, setErrors] = useState<{ fullName?: string; phoneNumber?: string }>({});

  const mutation = useMutation({
    mutationFn: () =>
      authApi.googleRegister({
        idToken: pending.idToken,
        fullName: fullName.trim(),
        phoneNumber: phoneNumber.trim(),
      }),
    onSuccess: onRegistered,
    onError: (error) => {
      if (getApiError(error)?.code === 'PHONE_NUMBER_ALREADY_EXISTS') {
        setErrors({ phoneNumber: getErrorMessage(error) });
      }
    },
  });

  const submit = (event: FormEvent) => {
    event.preventDefault();
    const next: typeof errors = {};
    if (!fullName.trim()) next.fullName = 'Vui lòng nhập họ và tên';
    else if (fullName.trim().length > 100) next.fullName = 'Họ và tên tối đa 100 ký tự';
    if (!phoneNumber.trim()) next.phoneNumber = 'Vui lòng nhập số điện thoại';
    else if (!isValidVietnamesePhone(phoneNumber.trim()))
      next.phoneNumber = 'Số điện thoại di động Việt Nam không hợp lệ';
    setErrors(next);
    if (Object.keys(next).length === 0 && !mutation.isPending) mutation.mutate();
  };

  const showBanner =
    mutation.isError && getApiError(mutation.error)?.code !== 'PHONE_NUMBER_ALREADY_EXISTS';

  return (
    <form noValidate onSubmit={submit} className="grid gap-4 rounded-lg border p-4">
      <div className="grid gap-1">
        <h2 className="font-semibold">Hoàn tất đăng ký</h2>
        <p className="text-sm text-muted-foreground">
          Tạo tài khoản khách hàng cho <strong className="break-all">{pending.email}</strong>. Vui
          lòng bổ sung số điện thoại liên hệ.
        </p>
      </div>
      {showBanner && (
        <Alert variant="destructive" role="alert">
          <AlertCircle aria-hidden="true" />
          <p>{getErrorMessage(mutation.error)}</p>
        </Alert>
      )}
      <FormField id="googleFullName" label="Họ và tên" error={errors.fullName}>
        <Input
          {...fieldA11y('googleFullName', errors.fullName)}
          autoComplete="name"
          value={fullName}
          onChange={(event) => setFullName(event.target.value)}
        />
      </FormField>
      <FormField id="googlePhone" label="Số điện thoại" error={errors.phoneNumber}>
        <Input
          {...fieldA11y('googlePhone', errors.phoneNumber)}
          type="tel"
          inputMode="tel"
          autoComplete="tel"
          placeholder="0901 234 567"
          value={phoneNumber}
          onChange={(event) => setPhoneNumber(event.target.value)}
        />
      </FormField>
      <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <Button type="button" variant="outline" onClick={onCancel} disabled={mutation.isPending}>
          Hủy
        </Button>
        <Button type="submit" disabled={mutation.isPending}>
          {mutation.isPending && <Loader2 className="animate-spin" aria-hidden="true" />}
          Tạo tài khoản
        </Button>
      </div>
    </form>
  );
}
