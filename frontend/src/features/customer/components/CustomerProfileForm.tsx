import { zodResolver } from '@hookform/resolvers/zod';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Camera, Mail } from 'lucide-react';
import { useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { IconTile } from '@/components/IconTile';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { FormField } from '@/features/auth/components/FormField';
import { getApiError } from '@/features/auth/lib/error-messages';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { authStore } from '@/features/auth/session/auth-store';
import type { AuthUser } from '@/features/auth/types/auth';
import { customerApi } from '@/features/customer/api/customer-api';
import { AccountFeedback } from '@/features/customer/components/AccountFeedback';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import { CustomerAvatar } from '@/features/customer/components/CustomerAvatar';
import { profileSchema, type ProfileInput } from '@/features/customer/customer-schemas';

const dateFormat = new Intl.DateTimeFormat('vi-VN', {
  dateStyle: 'long',
  timeZone: 'Asia/Ho_Chi_Minh',
});

export function CustomerProfileForm({ profile }: { profile: AuthUser }) {
  const queryClient = useQueryClient();
  const [preview, setPreview] = useState<File | null>(null);
  const [photoError, setPhotoError] = useState('');
  const [message, setMessage] = useState('');
  const [confirm, setConfirm] = useState(false);
  const picker = useRef<HTMLInputElement>(null);
  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors },
  } = useForm<ProfileInput>({
    resolver: zodResolver(profileSchema),
    defaultValues: { fullName: profile.fullName, phoneNumber: profile.phoneNumber },
  });

  function updateProfile(user: AuthUser) {
    if (authStore.getState().user?.id !== user.id) return;
    queryClient.setQueryData(['auth', 'me'], user);
    authStore.updateUser(user);
  }

  const save = useMutation({
    mutationFn: customerApi.updateProfile,
    onSuccess(user) {
      updateProfile(user);
      reset({ fullName: user.fullName, phoneNumber: user.phoneNumber });
      setMessage('Đã lưu thông tin cá nhân.');
    },
    onError(error) {
      if (getApiError(error)?.code === 'PHONE_NUMBER_ALREADY_EXISTS') {
        setError(
          'phoneNumber',
          { message: 'Số điện thoại này đã được sử dụng.' },
          { shouldFocus: true },
        );
      }
    },
  });
  const photo = useMutation({
    mutationFn: (file: File | null) =>
      file ? customerApi.uploadPhoto(file) : customerApi.removePhoto(),
    onSuccess(user, file) {
      updateProfile(user);
      setPreview(null);
      setConfirm(false);
      setMessage(file ? 'Đã cập nhật ảnh đại diện.' : 'Đã xóa ảnh đại diện.');
    },
  });
  const busy = save.isPending || photo.isPending;

  function selectPhoto(file?: File) {
    if (!file) return;
    setMessage('');
    photo.reset();
    setPreview(null);
    setPhotoError('');
    if (!['image/jpeg', 'image/png'].includes(file.type)) {
      setPhotoError('Vui lòng chọn ảnh JPG hoặc PNG.');
    } else if (file.size > 5 * 1024 * 1024) {
      setPhotoError('Ảnh đại diện tối đa 5 MB.');
    } else {
      setPreview(file);
    }
  }

  return (
    <div className="grid gap-5">
      <AccountFeedback message={message} />
      <Card aria-busy={photo.isPending}>
        <CardHeader>
          <CardTitle as="h2">Ảnh đại diện</CardTitle>
          <CardDescription>
            Ảnh JPG hoặc PNG, tối đa 5 MB và tối thiểu 100 × 100 px.
          </CardDescription>
        </CardHeader>
        <CardContent className="grid gap-4">
          <div className="flex flex-wrap items-center gap-4 sm:gap-6">
            <CustomerAvatar
              key={profile.avatarUrl}
              name={profile.fullName}
              url={profile.avatarUrl}
              preview={preview}
              className="size-24 text-3xl"
            />
            <div className="flex flex-wrap gap-2">
              <input
                ref={picker}
                type="file"
                accept="image/jpeg,image/png"
                hidden
                onChange={(event) => {
                  selectPhoto(event.currentTarget.files?.[0]);
                  event.currentTarget.value = '';
                }}
              />
              <Button variant="outline" disabled={busy} onClick={() => picker.current?.click()}>
                <Camera aria-hidden="true" /> {profile.avatarUrl ? 'Chọn ảnh mới' : 'Chọn ảnh'}
              </Button>
              {preview ? (
                <>
                  <Button disabled={busy} onClick={() => photo.mutate(preview)}>
                    {photo.isPending ? 'Đang tải ảnh…' : 'Lưu ảnh'}
                  </Button>
                  <Button
                    variant="ghost"
                    disabled={busy}
                    onClick={() => {
                      setPreview(null);
                      photo.reset();
                    }}
                  >
                    Hủy xem trước
                  </Button>
                </>
              ) : (
                profile.avatarUrl && (
                  <Button
                    variant="ghost"
                    disabled={busy}
                    onClick={() => {
                      setMessage('');
                      setPhotoError('');
                      photo.reset();
                      setConfirm(true);
                    }}
                  >
                    Xóa ảnh
                  </Button>
                )
              )}
            </div>
          </div>
          {!confirm && (
            <AccountFeedback
              error={photoError || photo.error}
              message={photoError || getApiError(photo.error)?.fieldErrors?.photo}
            />
          )}
        </CardContent>
      </Card>
      <Card>
        <CardHeader>
          <CardTitle as="h2">Thông tin cá nhân</CardTitle>
        </CardHeader>
        <CardContent>
          <form
            noValidate
            aria-busy={save.isPending}
            className="grid gap-5"
            onSubmit={handleSubmit((values) => {
              if (busy) return;
              setMessage('');
              save.mutate(values);
            })}
          >
            <AccountFeedback error={save.error} />
            <div className="grid gap-4 sm:grid-cols-2">
              <FormField id="profile-name" label="Họ và tên" error={errors.fullName?.message}>
                <Input
                  {...fieldA11y('profile-name', errors.fullName?.message)}
                  autoComplete="name"
                  maxLength={100}
                  {...register('fullName')}
                  disabled={save.isPending}
                />
              </FormField>
              <FormField
                id="profile-phone"
                label="Số điện thoại"
                error={errors.phoneNumber?.message}
              >
                <Input
                  {...fieldA11y('profile-phone', errors.phoneNumber?.message)}
                  type="tel"
                  autoComplete="tel"
                  maxLength={40}
                  {...register('phoneNumber')}
                  disabled={save.isPending}
                />
              </FormField>
            </div>
            <dl className="grid min-w-0 gap-4 border-t pt-5 sm:grid-cols-2">
              <div className="flex min-w-0 items-center gap-3">
                <IconTile icon={Mail} />
                <div className="min-w-0">
                  <dt className="text-sm text-muted-foreground">Email đăng ký</dt>
                  <dd className="font-semibold wrap-anywhere">{profile.email}</dd>
                </div>
              </div>
              <div>
                <dt className="text-sm text-muted-foreground">Ngày tạo tài khoản</dt>
                <dd className="font-semibold">
                  {profile.createdAt ? (
                    <time dateTime={profile.createdAt}>
                      {dateFormat.format(new Date(profile.createdAt))}
                    </time>
                  ) : (
                    'Chưa có thông tin'
                  )}
                </dd>
              </div>
            </dl>
            <Button
              type="submit"
              variant="highlight"
              className="justify-self-start"
              disabled={busy}
            >
              {save.isPending ? 'Đang lưu…' : 'Lưu thay đổi'}
            </Button>
          </form>
        </CardContent>
      </Card>
      {confirm && (
        <ConfirmDialog
          title="Xóa ảnh đại diện?"
          detail="Homivo sẽ hiển thị chữ cái đầu trong tên của bạn."
          action="Xóa ảnh"
          pending={photo.isPending}
          error={photo.error}
          onCancel={() => setConfirm(false)}
          onConfirm={() => photo.mutate(null)}
        />
      )}
    </div>
  );
}
