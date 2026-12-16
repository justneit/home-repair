import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation } from '@tanstack/react-query';
import { LockKeyhole } from 'lucide-react';
import { useForm } from 'react-hook-form';
import { IconTile } from '@/components/IconTile';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { FormField } from '@/features/auth/components/FormField';
import { PasswordInput } from '@/features/auth/components/PasswordInput';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { getApiError } from '@/features/auth/lib/error-messages';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { AccountFeedback } from '@/features/customer/components/AccountFeedback';
import {
  passwordChangeSchema,
  type PasswordInputValues,
} from '@/features/auth/schemas/password-change-schema';

const passwordFields = [
  { name: 'currentPassword', label: 'Mật khẩu hiện tại', autocomplete: 'current-password' },
  { name: 'newPassword', label: 'Mật khẩu mới', autocomplete: 'new-password' },
  { name: 'confirmPassword', label: 'Xác nhận mật khẩu mới', autocomplete: 'new-password' },
] as const;

export function ChangePasswordCard({
  changePassword,
}: {
  changePassword: (values: PasswordInputValues) => Promise<unknown>;
}) {
  const { user, endSession } = useAuth();
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<PasswordInputValues>({
    resolver: zodResolver(passwordChangeSchema),
    defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' },
  });
  const change = useMutation({
    mutationFn: changePassword,
    onSuccess() {
      endSession(user?.email);
    },
    onError(error) {
      const fieldErrors = getApiError(error)?.fieldErrors;
      for (const { name } of passwordFields) {
        if (fieldErrors?.[name]) setError(name, { message: fieldErrors[name] });
      }
    },
  });

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-3">
          <IconTile icon={LockKeyhole} />
          <CardTitle as="h2">Đổi mật khẩu</CardTitle>
        </div>
        <CardDescription>
          {user?.googleOnly === true
            ? 'Bạn đăng nhập bằng Google. Hãy quản lý mật khẩu trong tài khoản Google của bạn.'
            : 'Sau khi đổi mật khẩu, bạn sẽ cần đăng nhập lại trên tất cả thiết bị.'}
        </CardDescription>
      </CardHeader>
      {user?.googleOnly !== true && (
        <CardContent>
          <form
            noValidate
            className="grid max-w-md gap-5"
            aria-busy={change.isPending}
            onSubmit={handleSubmit((values) => {
              if (!change.isPending) change.mutate(values);
            })}
          >
            <AccountFeedback error={change.error} />
            {passwordFields.map(({ name, label, autocomplete }) => {
              const error = errors[name]?.message;
              return (
                <FormField key={name} id={name} label={label} error={error}>
                  <PasswordInput
                    {...fieldA11y(name, error)}
                    autoComplete={autocomplete}
                    {...register(name)}
                    disabled={change.isPending}
                  />
                </FormField>
              );
            })}
            <p className="text-sm text-muted-foreground">Mật khẩu mới cần ít nhất 8 ký tự.</p>
            <Button
              type="submit"
              variant="highlight"
              className="justify-self-start"
              disabled={change.isPending}
            >
              {change.isPending ? 'Đang đổi mật khẩu…' : 'Đổi mật khẩu'}
            </Button>
          </form>
        </CardContent>
      )}
    </Card>
  );
}
