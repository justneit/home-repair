import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, Loader2 } from 'lucide-react';
import { useForm } from 'react-hook-form';
import { Link, useLocation } from 'react-router';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { FormField } from '@/features/auth/components/FormField';
import { GoogleSignIn } from '@/features/auth/components/GoogleSignIn';
import { PasswordInput } from '@/features/auth/components/PasswordInput';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { getErrorMessage } from '@/features/auth/lib/error-messages';
import { loginSchema, type LoginFormValues } from '@/features/auth/schemas/auth-schemas';

export interface LoginLocationState {
  registered?: boolean;
  passwordChanged?: boolean;
  /** A worker registered and the verification application awaits review. */
  workerPending?: boolean;
  email?: string;
  from?: string;
}

export function LoginForm() {
  const { login } = useAuth();
  const state = (useLocation().state ?? {}) as LoginLocationState;
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: state.email ?? '', password: '' },
  });
  // On success the auth state changes and GuestRoute redirects to the right page.
  const mutation = useMutation({ mutationFn: login });

  const onSubmit = handleSubmit((values) => {
    if (!mutation.isPending) mutation.mutate(values);
  });

  return (
    <Card>
      <CardHeader>
        <CardTitle className="text-3xl">Đăng nhập</CardTitle>
        <CardDescription>Chào mừng bạn quay lại Homivo.</CardDescription>
      </CardHeader>
      <CardContent className="grid gap-5">
        <form noValidate onSubmit={onSubmit} className="grid gap-5">
          {state.registered && !mutation.isError && (
            <Alert variant="success" role="status">
              <CheckCircle2 aria-hidden="true" />
              <p>
                {state.workerPending
                  ? 'Đăng ký thành công! Hồ sơ của bạn đang chờ quản trị viên duyệt. Hãy đăng nhập để theo dõi trạng thái.'
                  : 'Đăng ký thành công! Vui lòng đăng nhập để tiếp tục.'}
              </p>
            </Alert>
          )}
          {state.passwordChanged && !mutation.isError && (
            <Alert variant="success" role="status">
              <CheckCircle2 aria-hidden="true" />
              <p>Đã đổi mật khẩu. Vui lòng đăng nhập lại bằng mật khẩu mới.</p>
            </Alert>
          )}
          {mutation.isError && (
            <Alert variant="destructive" role="alert">
              <AlertCircle aria-hidden="true" />
              <p>{getErrorMessage(mutation.error)}</p>
            </Alert>
          )}

          <FormField id="email" label="Email" error={errors.email?.message}>
            <Input
              {...fieldA11y('email', errors.email?.message)}
              type="email"
              autoComplete="email"
              placeholder="ban@example.com"
              {...register('email')}
            />
          </FormField>

          <FormField id="password" label="Mật khẩu" error={errors.password?.message}>
            <PasswordInput
              {...fieldA11y('password', errors.password?.message)}
              autoComplete="current-password"
              {...register('password')}
            />
          </FormField>

          <Button type="submit" size="lg" disabled={mutation.isPending}>
            {mutation.isPending && <Loader2 className="animate-spin" aria-hidden="true" />}
            {mutation.isPending ? 'Đang đăng nhập...' : 'Đăng nhập'}
          </Button>
        </form>

        <GoogleSignIn text="signin_with" />

        <p className="text-center text-sm text-muted-foreground">
          Chưa có tài khoản?{' '}
          <Link
            to="/register"
            state={{ from: state.from }}
            className="font-medium text-foreground underline underline-offset-4"
          >
            Đăng ký ngay
          </Link>
        </p>
      </CardContent>
    </Card>
  );
}
