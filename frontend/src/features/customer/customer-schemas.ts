import { z } from 'zod';
import { isValidVietnamesePhone, registerSchema } from '@/features/auth/schemas/auth-schemas';

const phone = z
  .string()
  .trim()
  .max(40, 'Số điện thoại tối đa 40 ký tự.')
  .refine(isValidVietnamesePhone, 'Số điện thoại di động Việt Nam không hợp lệ.');
const name = registerSchema.shape.fullName;

export const profileSchema = z.object({ fullName: name, phoneNumber: phone });
export type ProfileInput = z.infer<typeof profileSchema>;

export const addressSchema = z.object({
  label: z.enum(['HOME', 'WORK', 'OTHER']),
  contactName: name,
  contactPhone: phone,
  provinceCode: z.string().regex(/^\d{2}$/u, 'Vui lòng chọn tỉnh hoặc thành phố.'),
  wardCode: z.string().regex(/^\d{5}$/u, 'Vui lòng chọn phường, xã hoặc đặc khu.'),
  streetAddress: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập địa chỉ cụ thể.')
    .max(255, 'Địa chỉ tối đa 255 ký tự.'),
  notes: z.string().trim().max(500, 'Ghi chú tối đa 500 ký tự.').nullable(),
  latitude: z.number().min(-90).max(90).nullish(),
  longitude: z.number().min(-180).max(180).nullish(),
});
export type AddressInput = z.infer<typeof addressSchema>;

export const addressLabels: Record<AddressInput['label'], string> = {
  HOME: 'Nhà riêng',
  WORK: 'Công ty',
  OTHER: 'Khác',
};
