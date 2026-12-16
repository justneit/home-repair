import { z } from 'zod';
import type { ScheduleType, ServiceRequestPayload } from '@/features/service-requests/types';

export const MAX_SCHEDULE_DAYS = 60;
export const MIN_BUDGET = 10_000;
export const MAX_BUDGET = 500_000_000;
/** Kept in an edit form: the request's current address snapshot. */
export const CURRENT_ADDRESS = 'current';

const VIETNAM_DATE = new Intl.DateTimeFormat('en-CA', {
  timeZone: 'Asia/Ho_Chi_Minh',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});
const VIETNAM_TIME = new Intl.DateTimeFormat('en-GB', {
  timeZone: 'Asia/Ho_Chi_Minh',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
});

/** Today and the current time in Vietnam, as yyyy-MM-dd and HH:mm. */
export function vietnamNow(now = new Date()) {
  return { date: VIETNAM_DATE.format(now), time: VIETNAM_TIME.format(now) };
}

export function addDays(date: string, days: number) {
  const value = new Date(`${date}T00:00:00Z`);
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}

export const requestFormSchema = z
  .object({
    categoryId: z.string().regex(/^\d+$/u, 'Vui lòng chọn loại dịch vụ.'),
    issue: z.string().nullable(),
    title: z
      .string()
      .trim()
      .min(5, 'Tiêu đề cần ít nhất 5 ký tự.')
      .max(120, 'Tiêu đề tối đa 120 ký tự.'),
    titleEdited: z.boolean(),
    description: z
      .string()
      .trim()
      .min(20, 'Hãy mô tả thêm một chút (ít nhất 20 ký tự) để thợ hiểu rõ vấn đề.')
      .max(2000, 'Mô tả tối đa 2000 ký tự.'),
    addressId: z.string().min(1, 'Vui lòng chọn hoặc thêm địa chỉ.'),
    scheduleType: z.enum(['ASAP', 'TODAY', 'SPECIFIC', 'FLEXIBLE']),
    preferredDate: z.string(),
    preferredTime: z.string(),
    estimatedBudget: z.string().regex(/^\d*$/u, 'Chỉ nhập số tiền bằng chữ số.'),
  })
  .superRefine((values, context) => {
    if (values.scheduleType === 'SPECIFIC') {
      const now = vietnamNow();
      if (!values.preferredDate || !values.preferredTime) {
        context.addIssue({
          code: 'custom',
          path: ['preferredDate'],
          message: 'Vui lòng chọn ngày và giờ mong muốn.',
        });
      } else if (`${values.preferredDate}T${values.preferredTime}` <= `${now.date}T${now.time}`) {
        context.addIssue({
          code: 'custom',
          path: ['preferredDate'],
          message: 'Thời gian mong muốn phải sau thời điểm hiện tại.',
        });
      } else if (values.preferredDate > addDays(now.date, MAX_SCHEDULE_DAYS)) {
        context.addIssue({
          code: 'custom',
          path: ['preferredDate'],
          message: `Chỉ có thể hẹn trong vòng ${MAX_SCHEDULE_DAYS} ngày tới.`,
        });
      }
    }
    const budget = Number(values.estimatedBudget);
    if (values.estimatedBudget && (budget < MIN_BUDGET || budget > MAX_BUDGET)) {
      context.addIssue({
        code: 'custom',
        path: ['estimatedBudget'],
        message: 'Ngân sách cần từ 10.000 ₫ đến 500.000.000 ₫.',
      });
    }
  });

export type RequestFormValues = z.infer<typeof requestFormSchema>;
export type RequestField = keyof RequestFormValues;

export const STEP_FIELDS: RequestField[][] = [
  ['categoryId', 'title', 'description'],
  ['addressId', 'scheduleType', 'preferredDate', 'preferredTime', 'estimatedBudget'],
  [],
];

/** The step that shows a field returned by the API (attachments belong to step 1). */
export function stepOfField(field: string) {
  const index = STEP_FIELDS.findIndex((fields) => (fields as string[]).includes(field));
  return index === -1 ? 0 : index;
}

export const EMPTY_FORM: RequestFormValues = {
  categoryId: '',
  issue: null,
  title: '',
  titleEdited: false,
  description: '',
  addressId: '',
  scheduleType: 'FLEXIBLE' satisfies ScheduleType,
  preferredDate: '',
  preferredTime: '',
  estimatedBudget: '',
};

export function toPayload(
  values: RequestFormValues,
  extra: Pick<ServiceRequestPayload, 'clientRequestId' | 'removedAttachmentIds'> = {},
): ServiceRequestPayload {
  const specific = values.scheduleType === 'SPECIFIC';
  return {
    ...extra,
    categoryId: Number(values.categoryId),
    title: values.title.trim(),
    description: values.description.trim(),
    addressId: values.addressId === CURRENT_ADDRESS ? null : Number(values.addressId),
    scheduleType: values.scheduleType,
    preferredDate: specific ? values.preferredDate : null,
    preferredTime: specific ? values.preferredTime : null,
    estimatedBudget: values.estimatedBudget ? Number(values.estimatedBudget) : null,
  };
}

/** Attachment limits, mirrored from the API (which enforces them). */
export const ATTACHMENT_RULES = {
  maxFiles: 6,
  maxVideos: 1,
  maxImageBytes: 5 * 1024 * 1024,
  maxVideoBytes: 20 * 1024 * 1024,
  imageTypes: ['image/jpeg', 'image/png', 'image/webp'],
  videoTypes: ['video/mp4', 'video/quicktime', 'video/webm'],
};

export function isVideoFile(file: File) {
  return ATTACHMENT_RULES.videoTypes.includes(file.type);
}

/**
 * Adds the picked files that fit the limits. `kept` counts existing attachments that stay.
 * Returns the new list and a message for the files that were skipped.
 */
export function addAttachments(
  current: File[],
  picked: File[],
  kept: { total: number; videos: number },
): { files: File[]; error?: string } {
  const files = [...current];
  let error: string | undefined;
  for (const file of picked) {
    const video = isVideoFile(file);
    const total = kept.total + files.length;
    const videos = kept.videos + files.filter(isVideoFile).length;
    if (!video && !ATTACHMENT_RULES.imageTypes.includes(file.type)) {
      error = `“${file.name}” không phải ảnh JPG, PNG, WebP hoặc video MP4, MOV, WebM.`;
    } else if (total >= ATTACHMENT_RULES.maxFiles) {
      error = `Tối đa ${ATTACHMENT_RULES.maxFiles} ảnh hoặc video cho mỗi yêu cầu.`;
    } else if (video && videos >= ATTACHMENT_RULES.maxVideos) {
      error = 'Mỗi yêu cầu chỉ đính kèm 1 video.';
    } else if (video && file.size > ATTACHMENT_RULES.maxVideoBytes) {
      error = `Video “${file.name}” vượt quá 20 MB.`;
    } else if (!video && file.size > ATTACHMENT_RULES.maxImageBytes) {
      error = `Ảnh “${file.name}” vượt quá 5 MB.`;
    } else {
      files.push(file);
    }
  }
  return { files, error };
}
