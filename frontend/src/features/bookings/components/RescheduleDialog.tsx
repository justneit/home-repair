import { useId, useState } from 'react';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { addDays, timeRange, vietnamToday } from '@/features/bookings/lib/labels';
import type { BookingAppointment, ReschedulePayload } from '@/features/bookings/types';
import { getApiError } from '@/features/auth/lib/error-messages';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import { formatCalendarDate } from '@/features/service-requests/lib/labels';

/** Proposes a new appointment (same duration). The other party has to accept it. */
export function RescheduleDialog({
  appointment,
  counterpart,
  pending,
  error,
  onClose,
  onSubmit,
}: {
  appointment: BookingAppointment;
  /** Who has to accept: "thợ" or "khách hàng". */
  counterpart: string;
  pending: boolean;
  error: unknown;
  onClose: () => void;
  onSubmit: (payload: ReschedulePayload) => void;
}) {
  const id = useId();
  const today = vietnamToday();
  const [date, setDate] = useState(appointment.date < today ? today : appointment.date);
  const [time, setTime] = useState(appointment.time.slice(0, 5));
  const [reason, setReason] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const server = getApiError(error)?.fieldErrors ?? {};
  const shown = { ...server, ...errors };

  function submit() {
    const next: Record<string, string> = {};
    if (!date || date < today) next.date = 'Chọn ngày từ hôm nay trở đi.';
    else if (date > addDays(today, 60)) next.date = 'Chỉ hẹn trong vòng 60 ngày tới.';
    if (!time) next.time = 'Chọn giờ hẹn.';
    else if (Date.parse(`${date}T${time}+07:00`) < Date.now() + 30 * 60000)
      next.time = 'Vui lòng đặt lịch trước ít nhất 30 phút.';
    if (date === appointment.date && `${time}:00` === appointment.time)
      next.date = 'Thời gian mới cần khác lịch hiện tại.';
    if (reason.trim().length < 5) next.reason = 'Vui lòng nhập lý do (ít nhất 5 ký tự).';
    setErrors(next);
    if (Object.keys(next).length === 0 && !pending) {
      onSubmit({ date, time: `${time}:00`, reason: reason.trim() });
    }
  }

  return (
    <ConfirmDialog
      title="Đề xuất đổi lịch hẹn"
      detail={`Lịch hiện tại: ${timeRange(appointment)}, ${formatCalendarDate(
        appointment.date,
      )}. Lịch chỉ thay đổi khi ${counterpart} đồng ý; lịch cũ được giữ nếu không có phản hồi trong 24 giờ hoặc đã đến giờ hẹn cũ hay còn dưới 30 phút trước giờ mới.`}
      action="Gửi đề xuất"
      actionVariant="default"
      pendingLabel="Đang gửi…"
      cancelLabel="Quay lại"
      pending={pending}
      error={error}
      onCancel={onClose}
      onConfirm={submit}
    >
      <div className="grid gap-3 sm:grid-cols-2">
        <Field id={`${id}-date`} label="Ngày mới" error={shown.date}>
          <Input
            id={`${id}-date`}
            type="date"
            min={today}
            max={addDays(today, 60)}
            value={date}
            aria-invalid={shown.date ? true : undefined}
            aria-describedby={shown.date ? `${id}-date-error` : undefined}
            onChange={(event) => setDate(event.target.value)}
          />
        </Field>
        <Field id={`${id}-time`} label="Giờ mới" error={shown.time}>
          <Input
            id={`${id}-time`}
            type="time"
            step={60}
            value={time}
            aria-invalid={shown.time ? true : undefined}
            aria-describedby={shown.time ? `${id}-time-error` : undefined}
            onChange={(event) => setTime(event.target.value)}
          />
        </Field>
      </div>
      <Field id={`${id}-reason`} label="Lý do đổi lịch" error={shown.reason}>
        <Textarea
          id={`${id}-reason`}
          rows={3}
          maxLength={500}
          value={reason}
          aria-invalid={shown.reason ? true : undefined}
          aria-describedby={shown.reason ? `${id}-reason-error` : undefined}
          placeholder="Ví dụ: Tôi có việc đột xuất vào buổi sáng"
          onChange={(event) => setReason(event.target.value)}
        />
      </Field>
    </ConfirmDialog>
  );
}

function Field({
  id,
  label,
  error,
  children,
}: {
  id: string;
  label: string;
  error?: string;
  children: React.ReactNode;
}) {
  return (
    <div className="grid gap-1.5">
      <Label htmlFor={id}>{label}</Label>
      {children}
      {error && (
        <p id={`${id}-error`} className="text-sm text-destructive">
          {error}
        </p>
      )}
    </div>
  );
}
