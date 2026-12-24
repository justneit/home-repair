import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation } from '@tanstack/react-query';
import { AlertCircle, ArrowRight, Loader2 } from 'lucide-react';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useLocation, useNavigate } from 'react-router';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { authApi } from '@/features/auth/api/auth-api';
import { EmailCodeVerification } from '@/features/auth/components/EmailCodeVerification';
import { FormField } from '@/features/auth/components/FormField';
import { GoogleSignIn } from '@/features/auth/components/GoogleSignIn';
import type { LoginLocationState } from '@/features/auth/components/LoginForm';
import { PasswordInput } from '@/features/auth/components/PasswordInput';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { getApiError, getErrorMessage } from '@/features/auth/lib/error-messages';
import {
  registerSchema,
  type RegisterFormInput,
  type RegisterFormValues,
} from '@/features/auth/schemas/auth-schemas';
import type { EmailCodeSent } from '@/features/auth/types/auth';

export function RegisterForm() {
  const navigate = useNavigate();
  const from = (useLocation().state as LoginLocationState | null)?.from;
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<RegisterFormInput, unknown, RegisterFormValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: {
      fullName: '',
      email: '',
      phoneNumber: '',
      password: '',
      confirmPassword: '',
    },
  });

  // Set once the email code has been sent: the form is replaced by the code step.
  const [pending, setPending] = useState<{ values: RegisterFormValues; sent: EmailCodeSent }>();

  const showFieldError = (error: unknown) => {
    const code = getApiError(error)?.code;
    if (code === 'EMAIL_ALREADY_EXISTS') {
      setError('email', { message: getErrorMessage(error) });
    } else if (code === 'PHONE_NUMBER_ALREADY_EXISTS') {
      setError('phoneNumber', { message: getErrorMessage(error) });
    }
  };

  // Step 1: email the verification code.
  const sendCode = useMutation({
    mutationFn: (values: RegisterFormValues) =>
      authApi.sendEmailCode({ email: values.email, phoneNumber: values.phoneNumber }),
    onSuccess: (sent, values) => setPending({ values, sent }),
    onError: showFieldError,
  });

  // Step 2: the code was correct; create the account.
  const mutation = useMutation({
    mutationFn: ({ values, token }: { values: RegisterFormValues; token: string }) =>
      authApi.register({
        fullName: values.fullName,
        email: values.email,
        phoneNumber: values.phoneNumber,
        password: values.password,
        role: 'CUSTOMER',
        emailVerificationToken: token,
      }),
    onSuccess: (user) => {
      const state: LoginLocationState = { registered: true, email: user.email, from };
      navigate('/login', { replace: true, state });
    },
    onError: (error) => {
      setPending(undefined);
      showFieldError(error);
    },
  });

  const onSubmit = handleSubmit((values) => {
    if (!sendCode.isPending) sendCode.mutate(values);
  });

  const failed = mutation.error ?? sendCode.error;
  const apiErrorCode = getApiError(failed)?.code;
  const showErrorBanner =
    failed !== null &&
    apiErrorCode !== 'EMAIL_ALREADY_EXISTS' &&
    apiErrorCode !== 'PHONE_NUMBER_ALREADY_EXISTS';

  return (
    <>
      <CardHeader className="mb-6 px-0 text-center">
        <CardTitle className="text-3xl font-extrabold text-primary">
          {pending ? 'Xác thực email' : 'Tạo tài khoản'}
        </CardTitle>
        {!pending && <CardDescription>Đăng ký miễn phí để tìm thợ gần bạn.</CardDescription>}
      </CardHeader>
      <CardContent className="grid grid-cols-1 gap-5 px-0">
        {pending ? (
          <EmailCodeVerification
            email={pending.sent.email}
            phoneNumber={pending.values.phoneNumber}
            resendAfterSeconds={pending.sent.resendAfterSeconds}
            busy={mutation.isPending}
            onVerified={(token) => mutation.mutate({ values: pending.values, token })}
            onChangeEmail={() => setPending(undefined)}
          />
        ) : (
          <form noValidate onSubmit={onSubmit} className="grid gap-4">
            {showErrorBanner && (
              <Alert variant="destructive" role="alert">
                <AlertCircle aria-hidden="true" />
                <p>{getErrorMessage(failed)}</p>
              </Alert>
            )}

            <div className="grid gap-4 sm:grid-cols-2">
              <FormField id="fullName" label="Họ và tên" error={errors.fullName?.message}>
                <Input
                  {...fieldA11y('fullName', errors.fullName?.message)}
                  autoComplete="name"
                  placeholder="Nguyễn Văn A"
                  {...register('fullName')}
                />
              </FormField>

              <FormField id="phoneNumber" label="Số điện thoại" error={errors.phoneNumber?.message}>
                <Input
                  {...fieldA11y('phoneNumber', errors.phoneNumber?.message)}
                  type="tel"
                  inputMode="tel"
                  autoComplete="tel"
                  placeholder="0901 234 567"
                  {...register('phoneNumber')}
                />
              </FormField>
            </div>

            <FormField id="email" label="Email" error={errors.email?.message}>
              <Input
                {...fieldA11y('email', errors.email?.message)}
                type="email"
                autoComplete="email"
                placeholder="ban@example.com"
                {...register('email')}
              />
            </FormField>
            <div className="grid gap-4 sm:grid-cols-2">
              <FormField id="password" label="Mật khẩu" error={errors.password?.message}>
                <PasswordInput
                  {...fieldA11y('password', errors.password?.message)}
                  autoComplete="new-password"
                  placeholder="Ít nhất 8 ký tự"
                  {...register('password')}
                />
              </FormField>

              <FormField
                id="confirmPassword"
                label="Xác nhận mật khẩu"
                error={errors.confirmPassword?.message}
              >
                <PasswordInput
                  {...fieldA11y('confirmPassword', errors.confirmPassword?.message)}
                  autoComplete="new-password"
                  placeholder="Nhập lại mật khẩu"
                  {...register('confirmPassword')}
                />
              </FormField>
            </div>
            <Button type="submit" size="lg" className="mt-1" disabled={sendCode.isPending}>
              {sendCode.isPending && <Loader2 className="animate-spin" aria-hidden="true" />}
              {sendCode.isPending ? 'Đang gửi mã xác thực...' : 'Đăng ký'}
              {!sendCode.isPending && <ArrowRight aria-hidden="true" />}
            </Button>
            <p className="text-center text-xs text-muted-foreground">
              Bạn sẽ nhận mã xác thực qua email.
            </p>
          </form>
        )}

        {!pending && <GoogleSignIn text="signup_with" />}

        <p className="text-center text-sm text-muted-foreground">
          Đã có tài khoản?{' '}
          <Link
            to="/login"
            state={{ from }}
            className="font-semibold text-success-strong underline-offset-4 hover:underline"
          >
            Đăng nhập
          </Link>
        </p>
      </CardContent>
    </>
  );
}
