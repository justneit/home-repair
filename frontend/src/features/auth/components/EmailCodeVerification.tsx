import { useMutation } from '@tanstack/react-query';
import { AlertCircle, Loader2, MailCheck } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { authApi } from '@/features/auth/api/auth-api';
import { getErrorMessage } from '@/features/auth/lib/error-messages';

interface EmailCodeVerificationProps {
  email: string;
  phoneNumber?: string;
  resendAfterSeconds: number;
  onVerified: (verificationToken: string) => void;
  onChangeEmail: () => void;
  /** Shown on the confirm button while the caller finishes (e.g. creates the account). */
  busy?: boolean;
}

/**
 * Second step of registration: the user enters the 6-digit code emailed to them. Uses plain
 * buttons (no nested form) so it can sit inside another form.
 */
export function EmailCodeVerification({
  email,
  phoneNumber,
  resendAfterSeconds,
  onVerified,
  onChangeEmail,
  busy = false,
}: EmailCodeVerificationProps) {
  const [code, setCode] = useState('');
  const [error, setError] = useState<string>();
  const [resent, setResent] = useState(false);
  const [cooldown, setCooldown] = useState(resendAfterSeconds);

  useEffect(() => {
    if (cooldown <= 0) return;
    const timer = setTimeout(() => setCooldown((value) => value - 1), 1000);
    return () => clearTimeout(timer);
  }, [cooldown]);

  const verify = useMutation({
    mutationFn: () => authApi.verifyEmailCode({ email, code }),
    onSuccess: (result) => onVerified(result.verificationToken),
    onError: (err) => setError(getErrorMessage(err)),
  });

  const resend = useMutation({
    mutationFn: () => authApi.sendEmailCode({ email, phoneNumber }),
    onSuccess: (sent) => {
      setCooldown(sent.resendAfterSeconds);
      setCode('');
      setError(undefined);
      setResent(true);
    },
    onError: (err) => setError(getErrorMessage(err)),
  });

  const submit = () => {
    if (!/^\d{6}$/.test(code)) {
      setError('Vui lòng nhập đủ 6 chữ số');
      return;
    }
    setError(undefined);
    verify.mutate();
  };

  const working = verify.isPending || busy;

  return (
    <div className="grid gap-5">
      <Alert role="status">
        <MailCheck aria-hidden="true" />
        <p>
          {resent ? 'Đã gửi lại mã' : 'Chúng tôi đã gửi mã xác thực 6 số'} đến{' '}
          <strong className="break-all">{email}</strong>. Mã có hiệu lực trong 10 phút. Hãy kiểm tra
          cả hộp thư Spam.
        </p>
      </Alert>

      <div className="grid gap-2">
        <Label htmlFor="emailCode">Mã xác thực</Label>
        <Input
          id="emailCode"
          value={code}
          inputMode="numeric"
          autoComplete="one-time-code"
          maxLength={6}
          placeholder="••••••"
          className="max-w-48 text-center font-mono text-lg tracking-[0.5em]"
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? 'emailCode-error' : undefined}
          onChange={(event) => setCode(event.target.value.replace(/\D/g, '').slice(0, 6))}
          onKeyDown={(event) => {
            if (event.key === 'Enter') {
              event.preventDefault();
              submit();
            }
          }}
        />
        {error && (
          <p id="emailCode-error" className="flex items-center gap-1.5 text-sm text-destructive">
            <AlertCircle className="size-4 shrink-0" aria-hidden="true" />
            {error}
          </p>
        )}
      </div>

      <div className="flex flex-col gap-3 sm:flex-row sm:items-center">
        <Button type="button" onClick={submit} disabled={working}>
          {working && <Loader2 className="animate-spin" aria-hidden="true" />}
          {working ? 'Đang xác thực...' : 'Xác nhận'}
        </Button>
        <Button
          type="button"
          variant="ghost"
          onClick={() => resend.mutate()}
          disabled={cooldown > 0 || resend.isPending || working}
        >
          {cooldown > 0 ? `Gửi lại mã (${cooldown}s)` : 'Gửi lại mã'}
        </Button>
        <Button
          type="button"
          variant="link"
          className="sm:ml-auto"
          onClick={onChangeEmail}
          disabled={working}
        >
          Đổi email
        </Button>
      </div>
    </div>
  );
}
