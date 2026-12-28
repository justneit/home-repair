import type {
  ActorRole,
  AdjustmentStatus,
  BookingAction,
  BookingAppointment,
  BookingStatus,
  ClosureReason,
  PaymentStatus,
  RescheduleStatus,
} from '@/features/bookings/types';
import { appointmentLabel, formatDuration } from '@/features/quotations/lib/labels';

export const BOOKING_STATUS_LABEL: Record<BookingStatus, string> = {
  CONFIRMED: 'Đã xác nhận lịch',
  ON_THE_WAY: 'Thợ đang đến',
  ARRIVED: 'Thợ đã đến',
  IN_PROGRESS: 'Đang sửa chữa',
  AWAITING_CONFIRMATION: 'Chờ xác nhận kết quả',
  AWAITING_PAYMENT: 'Chờ thanh toán',
  COMPLETED: 'Hoàn tất',
  CANCELLED: 'Đã hủy',
  TERMINATED: 'Đã dừng',
  DISPUTED: 'Đang khiếu nại',
};

/** The happy path shown as the progress timeline. */
export const BOOKING_STEPS: { status: BookingStatus; label: string }[] = [
  { status: 'CONFIRMED', label: 'Xác nhận lịch' },
  { status: 'ON_THE_WAY', label: 'Đang đến' },
  { status: 'ARRIVED', label: 'Đã đến' },
  { status: 'IN_PROGRESS', label: 'Sửa chữa' },
  { status: 'AWAITING_CONFIRMATION', label: 'Nghiệm thu' },
  { status: 'AWAITING_PAYMENT', label: 'Thanh toán' },
];

export const BOOKING_ACTION_LABEL: Record<BookingAction, string> = {
  CREATED: 'Lịch hẹn được xác nhận',
  CONTACT_REQUESTED: 'Đã gửi yêu cầu liên lạc tại điểm hẹn',
  CHECKED_IN: 'Thợ báo đã đến, chờ mã xác nhận',
  DEPARTED: 'Thợ bắt đầu di chuyển',
  ARRIVED: 'Thợ đã đến nơi',
  WORK_STARTED: 'Bắt đầu sửa chữa',
  ADJUSTMENT_PROPOSED: 'Đề xuất điều chỉnh giá',
  ADJUSTMENT_APPROVED: 'Đồng ý điều chỉnh giá',
  ADJUSTMENT_REJECTED: 'Từ chối điều chỉnh giá',
  ADJUSTMENT_WITHDRAWN: 'Rút đề xuất điều chỉnh giá',
  RESCHEDULE_PROPOSED: 'Đề xuất đổi lịch',
  RESCHEDULE_ACCEPTED: 'Đồng ý đổi lịch',
  RESCHEDULE_REJECTED: 'Từ chối đổi lịch',
  RESCHEDULE_EXPIRED: 'Đề xuất đổi lịch đã hết hạn',
  RESCHEDULE_WITHDRAWN: 'Rút đề xuất đổi lịch',
  COMPLETION_SUBMITTED: 'Gửi kết quả sửa chữa',
  COMPLETION_CONFIRMED: 'Xác nhận hoàn thành',
  ISSUE_REPORTED: 'Báo vấn đề chưa xử lý',
  CANCELLED: 'Hủy lịch hẹn',
  NO_SHOW_REPORTED: 'Báo vắng mặt',
  TERMINATED: 'Dừng dịch vụ',
  DISPUTE_OPENED: 'Mở khiếu nại',
  PAYMENT_COMPLETED: 'Thanh toán hoàn tất',
  DISPUTE_RESOLVED: 'Khiếu nại đã được giải quyết',
  SETTLEMENT_REVISED: 'Điều chỉnh số tiền quyết toán',
  PAYMENT_WAIVED: 'Miễn thanh toán',
  ADMIN_CANCELLED: 'Quản trị viên hủy lịch hẹn',
  SERVICE_RESUMED: 'Tiếp tục dịch vụ sau khiếu nại',
};

export const ACTOR_LABEL: Record<ActorRole, string> = {
  CUSTOMER: 'Khách hàng',
  WORKER: 'Thợ',
  SYSTEM: 'Hệ thống',
  ADMIN: 'Quản trị viên',
};

export const CLOSURE_REASON_LABEL: Record<ClosureReason, string> = {
  INACTIVE: 'Tự đóng do quá lịch hẹn mà thợ chưa xuất phát',
  CUSTOMER_CANCELLED: 'Khách hàng hủy lịch',
  WORKER_CANCELLED: 'Thợ hủy lịch',
  CUSTOMER_NO_SHOW: 'Khách hàng vắng mặt',
  WORKER_NO_SHOW: 'Thợ không đến',
  UNABLE_TO_REPAIR: 'Thợ không thể sửa',
  ADJUSTMENT_REJECTED: 'Không thống nhất giá điều chỉnh',
  CUSTOMER_DECLINED: 'Khách hàng không sửa sau kiểm tra',
  DISPUTE: 'Khiếu nại',
  ADMIN_CANCELLED: 'Quản trị viên hủy lịch',
};

export const PAYMENT_STATUS_LABEL: Record<PaymentStatus, string> = {
  NOT_DUE: 'Chưa đến hạn',
  PENDING: 'Chờ thanh toán',
  NOT_REQUIRED: 'Không phát sinh',
  PAID: 'Đã thanh toán',
};

export const ADJUSTMENT_STATUS_LABEL: Record<AdjustmentStatus, string> = {
  PENDING: 'Chờ khách hàng',
  APPROVED: 'Đã đồng ý',
  REJECTED: 'Đã từ chối',
  WITHDRAWN: 'Đã rút',
  CANCELLED: 'Đã hủy',
};

export const RESCHEDULE_STATUS_LABEL: Record<RescheduleStatus, string> = {
  EXPIRED: 'Đã hết hạn',
  PENDING: 'Chờ phản hồi',
  ACCEPTED: 'Đã đồng ý',
  REJECTED: 'Đã từ chối',
  WITHDRAWN: 'Đã rút',
  CANCELLED: 'Đã hủy',
};

/** The current situation in one sentence, for the customer. */
export const CUSTOMER_NEXT_STEP: Record<BookingStatus, string> = {
  CONFIRMED: 'Lịch hẹn đã được xác nhận. Thợ sẽ đến theo giờ đã hẹn.',
  ON_THE_WAY: 'Thợ đang trên đường đến địa chỉ của bạn.',
  ARRIVED: 'Thợ đã đến và đang kiểm tra tình trạng.',
  IN_PROGRESS: 'Thợ đang sửa chữa theo giá đã thống nhất.',
  AWAITING_CONFIRMATION: 'Thợ đã gửi kết quả. Hãy kiểm tra và xác nhận hoàn thành.',
  AWAITING_PAYMENT: 'Bạn đã xác nhận kết quả. Khoản thanh toán cuối cùng đã được chốt.',
  COMPLETED: 'Dịch vụ đã hoàn tất.',
  CANCELLED: 'Lịch hẹn đã bị hủy.',
  TERMINATED: 'Dịch vụ đã dừng.',
  DISPUTED: 'Khiếu nại đang chờ Homivo xem xét. Hai bên tạm dừng mọi thao tác.',
};

/** The current situation in one sentence, for the worker. */
export const WORKER_NEXT_STEP: Record<BookingStatus, string> = {
  CONFIRMED: 'Bạn có thể bắt đầu di chuyển từ 2 giờ trước lịch hẹn.',
  ON_THE_WAY: 'Khi đến nơi, bấm “Đã đến nơi” để yêu cầu mã xác nhận từ khách.',
  ARRIVED: 'Kiểm tra tình trạng. Đề xuất điều chỉnh giá nếu cần trước khi bắt đầu.',
  IN_PROGRESS: 'Khi xong việc, gửi kết quả sửa chữa để khách hàng xác nhận.',
  AWAITING_CONFIRMATION: 'Đang chờ khách hàng xác nhận kết quả.',
  AWAITING_PAYMENT: 'Khách hàng đã xác nhận. Khoản thanh toán cuối cùng đã được chốt.',
  COMPLETED: 'Dịch vụ đã hoàn tất.',
  CANCELLED: 'Lịch hẹn đã bị hủy.',
  TERMINATED: 'Dịch vụ đã dừng.',
  DISPUTED: 'Khiếu nại đang chờ Homivo xem xét. Hai bên tạm dừng mọi thao tác.',
};

export function bookingTimeLabel(appointment: Pick<BookingAppointment, 'date' | 'time'>) {
  return appointmentLabel(appointment);
}

/** "09:00 – 10:30" of a booking appointment in Vietnam time. */
export function timeRange(appointment: Pick<BookingAppointment, 'time' | 'durationMinutes'>) {
  if (appointment.durationMinutes >= 24 * 60) {
    return `Từ ${appointment.time.slice(0, 5)}, trong ${formatDuration(appointment.durationMinutes)}`;
  }
  const [hours = 0, minutes = 0] = appointment.time.split(':').map(Number);
  const end = hours * 60 + minutes + appointment.durationMinutes;
  const endLabel = `${String(Math.floor(end / 60) % 24).padStart(2, '0')}:${String(end % 60).padStart(2, '0')}`;
  const nextDay = end >= 24 * 60 ? ' (hôm sau)' : '';
  return `${appointment.time.slice(0, 5)} – ${endLabel}${nextDay}`;
}

export { formatDuration };

/** Today's date (yyyy-MM-dd) in Vietnam time, used for date inputs and calendars. */
export function vietnamToday(now = new Date()) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).format(now);
}

export function addDays(date: string, days: number) {
  const value = new Date(`${date}T00:00:00Z`);
  value.setUTCDate(value.getUTCDate() + days);
  return value.toISOString().slice(0, 10);
}
