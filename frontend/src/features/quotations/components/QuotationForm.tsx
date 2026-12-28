import { zodResolver } from '@hookform/resolvers/zod';
import { useQuery } from '@tanstack/react-query';
import { Send } from 'lucide-react';
import { useEffect, useRef, type FormEvent } from 'react';
import { useForm, useWatch } from 'react-hook-form';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { Textarea } from '@/components/ui/textarea';
import { FormField } from '@/features/auth/components/FormField';
import { getApiError } from '@/features/auth/lib/error-messages';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { AccountFeedback } from '@/features/customer/components/AccountFeedback';
import { quotationKeys, workerQuotationsApi } from '@/features/quotations/api/quotations-api';
import { PriceBreakdown } from '@/features/quotations/components/PriceBreakdown';
import {
  DURATION_OPTIONS,
  estimatePricing,
  formatDuration,
} from '@/features/quotations/lib/labels';
import {
  EMPTY_QUOTATION,
  MAX_APPOINTMENT_DAYS,
  formField,
  quotationFormSchema,
  toPayload,
  type QuotationFormValues,
} from '@/features/quotations/lib/quotation-form';
import type { QuotationPayload } from '@/features/quotations/types';
import { addDays, vietnamNow } from '@/features/service-requests/lib/request-form';

/** Default commission shown until the server's setting has loaded. */
const DEFAULT_RATE = 0.1;

/**
 * Create or edit a quotation. Shows the estimated total and the worker's estimated proceeds while
 * typing; the server recalculates and stores the authoritative amounts.
 */
export function QuotationForm({
  initial = EMPTY_QUOTATION,
  submitLabel,
  pendingLabel,
  pending,
  error,
  onSubmit,
  onCancel,
}: {
  initial?: QuotationFormValues;
  submitLabel: string;
  pendingLabel: string;
  pending: boolean;
  error: unknown;
  /** Resolves when the request finished; errors are shown through `error`. */
  onSubmit: (payload: QuotationPayload) => Promise<unknown>;
  onCancel?: () => void;
}) {
  const pricing = useQuery({
    queryKey: quotationKeys.pricing,
    queryFn: workerQuotationsApi.pricing,
    staleTime: Infinity,
  });
  const {
    register,
    handleSubmit,
    setError,
    control,
    formState: { errors },
  } = useForm<QuotationFormValues>({
    resolver: zodResolver(quotationFormSchema),
    defaultValues: initial,
  });
  const submitting = useRef(false);
  const [labor, material, inspection] = useWatch({
    control,
    name: ['laborCost', 'materialCost', 'inspectionFee'],
  });
  const rate = pricing.data?.commissionRate ?? DEFAULT_RATE;
  const estimate = estimatePricing(Number(labor || 0), Number(material || 0), rate);
  const today = vietnamNow().date;

  useEffect(() => {
    for (const [field, message] of Object.entries(getApiError(error)?.fieldErrors ?? {})) {
      const name = formField(field);
      if (name) setError(name, { message });
    }
  }, [error, setError]);

  // Synchronous guard: a second click can arrive before the pending state has rendered.
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting.current || pending) return;
    submitting.current = true;
    void handleSubmit((values) => onSubmit(toPayload(values)))().finally(() => {
      submitting.current = false;
    });
  }

  return (
    <form noValidate className="grid gap-5" onSubmit={submit}>
      <fieldset className="grid gap-4">
        <legend className="mb-2 text-base font-bold">Chi phí ước tính</legend>
        <div className="grid gap-4 sm:grid-cols-2">
          <FormField id="q-labor" label="Tiền công (₫)" error={errors.laborCost?.message}>
            <Input
              {...fieldA11y('q-labor', errors.laborCost?.message)}
              inputMode="numeric"
              placeholder="Ví dụ: 300000"
              {...register('laborCost')}
            />
          </FormField>
          <FormField
            id="q-material"
            label="Vật tư, linh kiện (₫)"
            error={errors.materialCost?.message}
          >
            <Input
              {...fieldA11y('q-material', errors.materialCost?.message)}
              inputMode="numeric"
              placeholder="0 nếu không cần"
              {...register('materialCost')}
            />
          </FormField>
        </div>
        <FormField
          id="q-inspection"
          label="Phí kiểm tra nếu khách chủ động dừng (₫, không bắt buộc)"
          error={errors.inspectionFee?.message}
        >
          <Input
            {...fieldA11y('q-inspection', errors.inspectionFee?.message)}
            inputMode="numeric"
            placeholder="Để trống nếu miễn phí"
            {...register('inspectionFee')}
          />
        </FormField>
        <PriceBreakdown
          price={{
            laborCost: Number(labor || 0),
            materialCost: Number(material || 0),
            estimatedTotal: estimate.estimatedTotal,
            inspectionFee: inspection ? Number(inspection) : null,
          }}
          commission={{ ...estimate, rate }}
        />
      </fieldset>

      <FormField id="q-approach" label="Cách xử lý đề xuất" error={errors.approach?.message}>
        <Textarea
          {...fieldA11y('q-approach', errors.approach?.message)}
          rows={4}
          maxLength={2000}
          placeholder="Bạn sẽ kiểm tra và sửa như thế nào, cần thay linh kiện gì…"
          {...register('approach')}
        />
      </FormField>

      <fieldset className="grid gap-4 sm:grid-cols-3">
        <legend className="mb-2 text-base font-bold">Lịch hẹn đề xuất</legend>
        <FormField id="q-date" label="Ngày" error={errors.appointmentDate?.message}>
          <Input
            {...fieldA11y('q-date', errors.appointmentDate?.message)}
            type="date"
            min={today}
            max={addDays(today, MAX_APPOINTMENT_DAYS)}
            {...register('appointmentDate')}
          />
        </FormField>
        <FormField id="q-time" label="Giờ" error={errors.appointmentTime?.message}>
          <Input
            {...fieldA11y('q-time', errors.appointmentTime?.message)}
            type="time"
            step={900}
            {...register('appointmentTime')}
          />
        </FormField>
        <FormField
          id="q-duration"
          label="Thời gian thực hiện"
          error={errors.estimatedDurationMinutes?.message}
        >
          <NativeSelect
            {...fieldA11y('q-duration', errors.estimatedDurationMinutes?.message)}
            {...register('estimatedDurationMinutes')}
          >
            {DURATION_OPTIONS.map((minutes) => (
              <option key={minutes} value={minutes}>
                {formatDuration(minutes)}
              </option>
            ))}
          </NativeSelect>
        </FormField>
      </fieldset>

      <FormField id="q-notes" label="Ghi chú thêm (không bắt buộc)" error={errors.notes?.message}>
        <Textarea
          {...fieldA11y('q-notes', errors.notes?.message)}
          rows={2}
          maxLength={1000}
          {...register('notes')}
        />
      </FormField>

      {error && !getApiError(error)?.fieldErrors ? <AccountFeedback error={error} /> : null}
      <div className="flex flex-wrap justify-end gap-2">
        {onCancel && (
          <Button type="button" variant="outline" onClick={onCancel} disabled={pending}>
            Hủy
          </Button>
        )}
        <Button type="submit" disabled={pending}>
          <Send aria-hidden="true" />
          {pending ? pendingLabel : submitLabel}
        </Button>
      </div>
    </form>
  );
}
