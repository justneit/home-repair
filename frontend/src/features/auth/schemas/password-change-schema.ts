import { z } from 'zod';
import { registerSchema } from '@/features/auth/schemas/auth-schemas';

export const passwordChangeSchema = z
  .object({
    currentPassword: z
      .string()
      .min(1, 'Vui lòng nhập mật khẩu hiện tại.')
      .refine(
        (value) => new TextEncoder().encode(value).length <= 72,
        'Mật khẩu quá dài (tối đa 72 byte).',
      ),
    newPassword: registerSchema.shape.password,
    confirmPassword: registerSchema.shape.confirmPassword,
  })
  .refine((values) => values.newPassword === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Mật khẩu xác nhận không khớp.',
  })
  .refine((values) => values.newPassword !== values.currentPassword, {
    path: ['newPassword'],
    message: 'Mật khẩu mới phải khác mật khẩu hiện tại.',
  });
export type PasswordInputValues = z.infer<typeof passwordChangeSchema>;
