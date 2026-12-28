import { z } from 'zod';
import type { QuotationPayload, WorkerQuotationDetail } from '@/features/quotations/types';
import { addDays, vietnamNow } from '@/features/service-requests/lib/request-form';

export const MAX_APPOINTMENT_DAYS = 60;
export const MIN_LABOR = 10_000;
export const MAX_AMOUNT = 500_000_000;
export const MAX_INSPECTION_FEE = 5_000_000;

const amount = z.string().regex(/^\d*$/u, 'Chỉ nhập số tiền bằng chữ số.');

export const quotationFormSchema = z
  .object({
    laborCost: amount,
    materialCost: amount,
    inspectionFee: amount,
    approach: z
      .string()
      .trim()
      .min(20, 'Mô tả cách xử lý ít nhất 20 ký tự để khách hiểu rõ.')
      .max(2000, 'Cách xử lý tối đa 2000 ký tự.'),
    appointmentDate: z.string().min(1, 'Vui lòng chọn ngày hẹn.'),
    appointmentTime: z.string().min(1, 'Vui lòng chọn giờ hẹn.'),
    estimatedDurationMinutes: z.string().regex(/^\d+$/u, 'Vui lòng chọn thời gian thực hiện.'),
    notes: z.string().trim().max(1000, 'Ghi chú tối đa 1000 ký tự.'),
  })
  .superRefine((values, context) => {
    const labor = Number(values.laborCost || 0);
    if (!values.laborCost) {
      context.addIssue({
        code: 'custom',
        path: ['laborCost'],
        message: 'Vui lòng nhập tiền công.',
      });
    } else if (labor < MIN_LABOR || labor > MAX_AMOUNT) {
      context.addIssue({
        code: 'custom',
        path: ['laborCost'],
        message: 'Tiền công từ 10.000 ₫ đến 500.000.000 ₫.',
      });
    }
    if (Number(values.materialCost || 0) > MAX_AMOUNT) {
      context.addIssue({
        code: 'custom',
        path: ['materialCost'],
        message: 'Chi phí vật tư tối đa 500.000.000 ₫.',
      });
    }
    if (Number(values.inspectionFee || 0) > MAX_INSPECTION_FEE) {
      context.addIssue({
        code: 'custom',
        path: ['inspectionFee'],
        message: 'Phí kiểm tra tối đa 5.000.000 ₫.',
      });
    }
    if (values.appointmentDate && values.appointmentTime) {
      const now = vietnamNow();
      if (
        Date.parse(`${values.appointmentDate}T${values.appointmentTime}+07:00`) <
        Date.now() + 30 * 60000
      ) {
        context.addIssue({
          code: 'custom',
          path: ['appointmentDate'],
          message: 'Vui lòng đặt lịch trước ít nhất 30 phút.',
        });
      } else if (values.appointmentDate > addDays(now.date, MAX_APPOINTMENT_DAYS)) {
        context.addIssue({
          code: 'custom',
          path: ['appointmentDate'],
          message: `Chỉ có thể hẹn trong vòng ${MAX_APPOINTMENT_DAYS} ngày tới.`,
        });
      }
    }
  });

export type QuotationFormValues = z.infer<typeof quotationFormSchema>;

export const EMPTY_QUOTATION: QuotationFormValues = {
  laborCost: '',
  materialCost: '',
  inspectionFee: '',
  approach: '',
  appointmentDate: '',
  appointmentTime: '',
  estimatedDurationMinutes: '60',
  notes: '',
};

export function formValues(quotation: WorkerQuotationDetail): QuotationFormValues {
  return {
    laborCost: String(quotation.price.laborCost),
    materialCost: quotation.price.materialCost ? String(quotation.price.materialCost) : '',
    inspectionFee: quotation.price.inspectionFee ? String(quotation.price.inspectionFee) : '',
    approach: quotation.approach,
    appointmentDate: quotation.appointment.date,
    appointmentTime: quotation.appointment.time.slice(0, 5),
    estimatedDurationMinutes: String(quotation.appointment.durationMinutes),
    notes: quotation.notes ?? '',
  };
}

export function toPayload(values: QuotationFormValues): QuotationPayload {
  return {
    laborCost: Number(values.laborCost),
    materialCost: Number(values.materialCost || 0),
    inspectionFee: values.inspectionFee ? Number(values.inspectionFee) : null,
    approach: values.approach.trim(),
    appointmentDate: values.appointmentDate,
    appointmentTime: values.appointmentTime,
    estimatedDurationMinutes: Number(values.estimatedDurationMinutes),
    notes: values.notes.trim() || null,
  };
}

/** Server field names map 1:1 to form fields, except the duration. */
export function formField(field: string): keyof QuotationFormValues | undefined {
  if (field === 'estimatedDurationMinutes') return 'estimatedDurationMinutes';
  return field in EMPTY_QUOTATION ? (field as keyof QuotationFormValues) : undefined;
}
