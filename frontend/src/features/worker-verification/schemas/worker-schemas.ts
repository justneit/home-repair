import { z } from 'zod';
import { isValidVietnamesePhone } from '@/features/auth/schemas/auth-schemas';

export const MAX_FILE_BYTES = 5 * 1024 * 1024;
export const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
export const CERTIFICATE_TYPES = [...IMAGE_TYPES, 'application/pdf'];
export const MAX_CERTIFICATES = 5;
export const MAX_SERVICE_AREAS = 10;
export const MIN_AGE = 18;

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const MAX_PASSWORD_BYTES = 72;

/** Age in whole years on `today` for a yyyy-MM-dd date of birth. */
export function ageOn(dateOfBirth: string, today = new Date()): number {
  const [year, month, day] = dateOfBirth.split('-').map(Number);
  let age = today.getFullYear() - year;
  const beforeBirthday =
    today.getMonth() + 1 < month || (today.getMonth() + 1 === month && today.getDate() < day);
  if (beforeBirthday) age -= 1;
  return age;
}

function fileProblem(file: File, types: string[]): string | null {
  if (!types.includes(file.type)) {
    return types.includes('application/pdf')
      ? 'Chỉ nhận ảnh JPG, PNG, WEBP hoặc tệp PDF'
      : 'Chỉ nhận ảnh JPG, PNG hoặc WEBP';
  }
  if (file.size > MAX_FILE_BYTES) return 'Mỗi tệp tối đa 5 MB';
  return null;
}

/** A single image; `required` is false for resubmissions, where an empty value keeps the old file. */
function imageField(required: boolean, missingMessage: string) {
  return z
    .custom<File | null>((value) => value === null || value instanceof File)
    .superRefine((file, ctx) => {
      if (!file) {
        if (required) ctx.addIssue({ code: 'custom', message: missingMessage });
        return;
      }
      const problem = fileProblem(file, IMAGE_TYPES);
      if (problem) ctx.addIssue({ code: 'custom', message: problem });
    });
}

const certificatesField = z
  .array(z.custom<File>((value) => value instanceof File))
  .max(MAX_CERTIFICATES, `Tối đa ${MAX_CERTIFICATES} chứng chỉ`)
  .superRefine((files, ctx) => {
    const problem = files.map((file) => fileProblem(file, CERTIFICATE_TYPES)).find(Boolean);
    if (problem) ctx.addIssue({ code: 'custom', message: problem });
  });

const fullName = z
  .string()
  .trim()
  .min(1, 'Vui lòng nhập họ và tên')
  .max(100, 'Họ và tên tối đa 100 ký tự');

/** Professional + identity fields, shared by registration and resubmission. */
function applicationShape(
  filesRequired: boolean,
  facePhotoRequired: boolean,
  portraitRequired: boolean,
) {
  return {
    fullName,
    serviceCategoryIds: z
      .array(z.number())
      .min(1, 'Vui lòng chọn ít nhất một danh mục dịch vụ')
      .max(10, 'Chọn tối đa 10 danh mục'),
    yearsOfExperience: z
      .string()
      .trim()
      .min(1, 'Vui lòng nhập số năm kinh nghiệm')
      .regex(/^\d{1,2}$/, 'Số năm kinh nghiệm phải là số nguyên từ 0 đến 60')
      .refine((value) => Number(value) <= 60, 'Số năm kinh nghiệm phải là số nguyên từ 0 đến 60'),
    introduction: z
      .string()
      .trim()
      .min(30, 'Giới thiệu cần ít nhất 30 ký tự')
      .max(2000, 'Giới thiệu tối đa 2000 ký tự'),
    serviceAreas: z
      .array(z.string().trim().min(1).max(100, 'Mỗi khu vực tối đa 100 ký tự'))
      .min(1, 'Vui lòng thêm ít nhất một khu vực phục vụ')
      .max(MAX_SERVICE_AREAS, `Tối đa ${MAX_SERVICE_AREAS} khu vực`),
    dateOfBirth: z
      .string()
      .min(1, 'Vui lòng nhập ngày sinh')
      .regex(/^\d{4}-\d{2}-\d{2}$/, 'Ngày sinh không hợp lệ')
      .refine((value) => ageOn(value) >= MIN_AGE, `Bạn phải đủ ${MIN_AGE} tuổi trở lên`)
      .refine((value) => ageOn(value) <= 100, 'Ngày sinh không hợp lệ'),
    residentialAddress: z
      .string()
      .trim()
      .min(10, 'Địa chỉ cần ít nhất 10 ký tự')
      .max(255, 'Địa chỉ tối đa 255 ký tự'),
    profilePhoto: imageField(filesRequired, 'Vui lòng tải lên ảnh đại diện'),
    idCardFront: imageField(filesRequired, 'Vui lòng tải lên ảnh CCCD mặt trước'),
    idCardBack: imageField(filesRequired, 'Vui lòng tải lên ảnh CCCD mặt sau'),
    portrait: imageField(portraitRequired, 'Vui lòng tải lên ảnh chân dung'),
    facePhoto: imageField(facePhotoRequired, 'Vui lòng chụp ảnh khuôn mặt bằng camera'),
    certificates: certificatesField,
    identityDocumentConsent: z.boolean().refine((value) => value, 'Bạn cần đồng ý để tiếp tục'),
  };
}

/** The face photo taken by camera replaces the portrait, so only one of them is required. */
export const workerRegistrationSchema = (facePhotoRequired: boolean) =>
  z
    .object({
      ...applicationShape(true, facePhotoRequired, !facePhotoRequired),
      email: z
        .string()
        .trim()
        .min(1, 'Vui lòng nhập email')
        .max(255, 'Email tối đa 255 ký tự')
        .regex(EMAIL_PATTERN, 'Email không hợp lệ'),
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

/** Resubmission: files may be left empty to keep the previously submitted ones. */
export function applicationSchema(
  filesRequired: boolean,
  facePhotoRequired: boolean,
  portraitRequired: boolean,
) {
  return z.object(applicationShape(filesRequired, facePhotoRequired, portraitRequired));
}

export type WorkerRegistrationInput = z.input<ReturnType<typeof workerRegistrationSchema>>;
export type WorkerRegistrationValues = z.output<ReturnType<typeof workerRegistrationSchema>>;
export type ApplicationInput = z.input<ReturnType<typeof applicationSchema>>;
export type ApplicationValues = z.output<ReturnType<typeof applicationSchema>>;

/** Fields validated by each wizard step, in order. */
export const WIZARD_STEP_FIELDS = [
  ['fullName', 'email', 'phoneNumber', 'password', 'confirmPassword'],
  ['serviceCategoryIds', 'yearsOfExperience', 'introduction', 'serviceAreas'],
  [
    'dateOfBirth',
    'residentialAddress',
    'profilePhoto',
    'idCardFront',
    'idCardBack',
    'portrait',
    'facePhoto',
    'certificates',
  ],
  ['identityDocumentConsent'],
] as const satisfies readonly (readonly (keyof WorkerRegistrationInput)[])[];

/** Vietnamese message for a field the backend rejected (its messages are English). */
export function backendFieldMessage(field: string): string {
  if (field === 'facePhoto') return 'Vui lòng chụp lại ảnh khuôn mặt bằng camera';
  if (/^(profilePhoto|idCardFront|idCardBack|portrait|certificates)/.test(field)) {
    return 'Tệp không hợp lệ: chỉ nhận ảnh JPG, PNG, WEBP (chứng chỉ có thể là PDF), tối đa 5 MB, ảnh không quá nhỏ.';
  }
  const messages: Record<string, string> = {
    dateOfBirth: `Ngày sinh không hợp lệ hoặc chưa đủ ${MIN_AGE} tuổi`,
    serviceCategoryIds: 'Danh mục dịch vụ không hợp lệ hoặc đã ngừng hoạt động',
    email: 'Email không hợp lệ',
    phoneNumber: 'Số điện thoại không hợp lệ',
    identityDocumentConsent: 'Bạn cần đồng ý để tiếp tục',
  };
  return messages[field] ?? 'Giá trị không hợp lệ';
}
