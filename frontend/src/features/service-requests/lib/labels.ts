import type {
  RequestSchedule,
  ScheduleType,
  ServiceRequestAction,
  ServiceRequestStatus,
} from '@/features/service-requests/types';

export const STATUS_LABEL: Record<ServiceRequestStatus, string> = {
  OPEN: 'Đang nhận báo giá',
  EXPIRED: 'Đã hết hạn',
  ASSIGNED: 'Đã đặt lịch',
  IN_PROGRESS: 'Đang thực hiện',
  AWAITING_PAYMENT: 'Chờ thanh toán',
  COMPLETED: 'Hoàn tất',
  WORKER_CANCELLED: 'Có thể tìm thợ khác',
  CANCELLED: 'Đã hủy',
  TERMINATED: 'Đã dừng dịch vụ',
  DISPUTED: 'Đang khiếu nại',
};

/** Status groups of the request list ("Yêu cầu của tôi"). */
export const STATUS_FILTERS: { key: string; label: string; statuses: ServiceRequestStatus[] }[] = [
  { key: '', label: 'Tất cả', statuses: [] },
  { key: 'quoting', label: 'Đang nhận báo giá', statuses: ['OPEN', 'WORKER_CANCELLED'] },
  { key: 'booked', label: 'Đã đặt lịch', statuses: ['ASSIGNED'] },
  { key: 'active', label: 'Đang thực hiện', statuses: ['IN_PROGRESS', 'DISPUTED'] },
  { key: 'payment', label: 'Chờ thanh toán', statuses: ['AWAITING_PAYMENT'] },
  {
    key: 'closed',
    label: 'Đã kết thúc',
    statuses: ['COMPLETED', 'CANCELLED', 'TERMINATED', 'EXPIRED'],
  },
];

export const ACTION_LABEL: Record<ServiceRequestAction, string> = {
  CREATED: 'Đăng yêu cầu',
  EXPIRED: 'Hết thời hạn tìm thợ',
  UPDATED: 'Cập nhật yêu cầu',
  CANCELLED: 'Hủy yêu cầu',
  WORKER_ASSIGNED: 'Chọn thợ, lịch hẹn được xác nhận',
  SERVICE_STARTED: 'Thợ bắt đầu thực hiện',
  WORK_CONFIRMED: 'Xác nhận kết quả sửa chữa',
  BOOKING_CANCELLED: 'Lịch hẹn bị hủy',
  SERVICE_TERMINATED: 'Dừng dịch vụ',
  DISPUTE_OPENED: 'Mở khiếu nại',
  REOPENED: 'Mở lại để nhận báo giá',
  COMPLETED: 'Hoàn tất',
};

export const SCHEDULE_OPTIONS: { value: ScheduleType; label: string; hint: string }[] = [
  { value: 'ASAP', label: 'Càng sớm càng tốt', hint: 'Nhận báo giá trong 24 giờ' },
  { value: 'TODAY', label: 'Trong hôm nay', hint: 'Nhận báo giá đến hết hôm nay' },
  { value: 'SPECIFIC', label: 'Chọn ngày giờ', hint: 'Nhận báo giá đến giờ bạn chọn' },
  { value: 'FLEXIBLE', label: 'Linh hoạt', hint: 'Nhận báo giá trong 7 ngày' },
];

const dateFormat = new Intl.DateTimeFormat('vi-VN', {
  weekday: 'long',
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  timeZone: 'UTC',
});
const dateTime = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' });
const shortDate = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium' });
const money = new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' });

/** Formats a calendar date (yyyy-MM-dd) without shifting it by the local time zone. */
export function formatCalendarDate(value: string) {
  return dateFormat.format(new Date(`${value}T00:00:00Z`));
}

export function formatDateTime(value: string) {
  return dateTime.format(new Date(value));
}

export function formatShortDate(value: string) {
  return shortDate.format(new Date(value));
}

export function formatMoney(value: number) {
  return money.format(value);
}

export function scheduleLabel(schedule: RequestSchedule) {
  const option = SCHEDULE_OPTIONS.find(({ value }) => value === schedule.type);
  if (schedule.type === 'SPECIFIC' && schedule.preferredDate && schedule.preferredTime) {
    return `${schedule.preferredTime.slice(0, 5)}, ${formatCalendarDate(schedule.preferredDate)}`;
  }
  if (schedule.type === 'TODAY' && schedule.preferredDate) {
    return `Trong ngày ${formatCalendarDate(schedule.preferredDate)}`;
  }
  return option?.label ?? schedule.type;
}
