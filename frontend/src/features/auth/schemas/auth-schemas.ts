import { z } from 'zod';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
/** Vietnamese mobile: 0 or +84/84, then carrier prefix 3/5/7/8/9 and 8 digits. */
const VN_MOBILE_PATTERN = /^(?:0|\+?84)[35789]\d{8}$/;
/** BCrypt only uses the first 72 bytes; the backend rejects longer passwords. */
const MAX_PASSWORD_BYTES = 72;

export function isValidVietnamesePhone(value: string): boolean {
  return VN_MOBILE_PATTERN.test(value.replace(/[\s.\-()]/g, ''));
}

const email = z
  .string()
  .trim()
  .min(1, 'Vui lòng nhập email')
  .max(255, 'Email tối đa 255 ký tự')
  .regex(EMAIL_PATTERN, 'Email không hợp lệ');

export const loginSchema = z.object({
  email,
  password: z.string().min(1, 'Vui lòng nhập mật khẩu'),
});

export const registerSchema = z
  .object({
    fullName: z
      .string()
      .trim()
      .min(1, 'Vui lòng nhập họ và tên')
      .max(100, 'Họ và tên tối đa 100 ký tự'),
    email,
    phoneNumber: z
      .string()
      .trim()
      .min(1, 'Vui lòng nhập số điện thoại')
      .refine(isValidVietnamesePhone, 'Số điện thoại di động Việt Nam không hợp lệ'),
    password: z
      .string()
      .min(8, 'Mật khẩu phải có ít nhất 8 ký tự')
      .refine(
        (value) => new TextEncoder().encode(value).length <= MAX_PASSWORD_BYTES,
        'Mật khẩu quá dài (tối đa 72 byte)',
      ),
    confirmPassword: z.string().min(1, 'Vui lòng nhập lại mật khẩu'),
    role: z.enum(['CUSTOMER', 'WORKER'], { error: 'Vui lòng chọn loại tài khoản' }),
  })
  .refine((values) => values.password === values.confirmPassword, {
    path: ['confirmPassword'],
    message: 'Mật khẩu xác nhận không khớp',
    when: (payload) =>
      typeof payload.value === 'object' &&
      payload.value !== null &&
      'password' in payload.value &&
      'confirmPassword' in payload.value,
  });

export type LoginFormValues = z.infer<typeof loginSchema>;
export type RegisterFormInput = z.input<typeof registerSchema>;
export type RegisterFormValues = z.output<typeof registerSchema>;
