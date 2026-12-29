import { formatCalendarDate, formatMoney } from '@/features/service-requests/lib/labels';
import type {
  EligibilityIssue,
  JobSort,
  QuotationAction,
  QuotationAppointment,
  QuotationClosedReason,
  QuotationSort,
  QuotationStatus,
  QuotedFilter,
} from '@/features/quotations/types';

export { formatMoney };

export const QUOTATION_STATUS_LABEL: Record<QuotationStatus, string> = {
  SUBMITTED: 'Chờ khách phản hồi',
  ACCEPTED: 'Được chọn',
  WITHDRAWN: 'Đã rút',
  CLOSED: 'Đã đóng',
};

export const CLOSED_REASON_LABEL: Record<QuotationClosedReason, string> = {
  EXPIRED: 'Báo giá đã hết hạn.',
  REQUEST_EXPIRED: 'Yêu cầu tìm thợ đã hết hạn.',
  CUSTOMER_REJECTED: 'Khách hàng đã từ chối báo giá',
  ANOTHER_ACCEPTED: 'Khách hàng đã chọn thợ khác.',
  REQUEST_CANCELLED: 'Khách hàng đã hủy yêu cầu.',
  BOOKING_CANCELLED: 'Lịch hẹn đã bị hủy trước khi thực hiện.',
};

export const QUOTATION_ACTION_LABEL: Record<QuotationAction, string> = {
  SUBMITTED: 'Gửi báo giá',
  UPDATED: 'Cập nhật báo giá',
  WITHDRAWN: 'Rút báo giá',
  ACCEPTED: 'Khách hàng chọn báo giá',
  CLOSED: 'Báo giá được đóng',
};

/** Why a worker cannot quote a job (worker-facing). */
export const ISSUE_LABEL: Record<EligibilityIssue, string> = {
  ACCOUNT_INACTIVE: 'Tài khoản của bạn đang không hoạt động.',
  NOT_APPROVED: 'Hồ sơ của bạn cần được duyệt.',
  UNAVAILABLE: 'Bạn đang tạm ngừng nhận việc. Bật nhận việc trong hồ sơ để gửi báo giá.',
  NO_CATEGORIES: 'Bạn chưa có loại dịch vụ đang hoạt động được duyệt.',
  NO_SERVICE_AREAS: 'Bạn chưa chọn khu vực phục vụ theo phường, xã.',
  NOT_MATCHING: 'Yêu cầu không còn thuộc dịch vụ hoặc khu vực của bạn.',
  REQUEST_CLOSED: 'Yêu cầu đã đóng, không nhận báo giá mới.',
  EXPIRED: 'Báo giá đã hết hạn. Bạn có thể chờ báo giá mới.',
  FINANCIAL_RESTRICTION: 'Vui lòng kiểm tra hạn mức và tình trạng ví để nhận việc.',
  SCHEDULE_CONFLICT:
    'Bạn đã có lịch hẹn khác trùng hoặc cách dưới 15 phút so với thời gian của báo giá này.',
};

/** Why a customer cannot choose a quotation (customer-facing). */
export const UNAVAILABLE_REASON_LABEL: Record<EligibilityIssue, string> = {
  ACCOUNT_INACTIVE: 'Tài khoản của thợ đang tạm ngưng.',
  NOT_APPROVED: 'Thợ hiện chưa được xác minh.',
  UNAVAILABLE: 'Thợ đang tạm ngừng nhận việc.',
  NO_CATEGORIES: 'Thợ không còn cung cấp dịch vụ này.',
  NO_SERVICE_AREAS: 'Thợ không còn phục vụ khu vực này.',
  NOT_MATCHING: 'Thợ không còn phục vụ dịch vụ hoặc khu vực này.',
  REQUEST_CLOSED: 'Yêu cầu đã đóng.',
  EXPIRED: 'Báo giá đã hết hạn. Bạn có thể chờ báo giá mới.',
  FINANCIAL_RESTRICTION: 'Thợ hiện không thể nhận việc mới.',
  SCHEDULE_CONFLICT: 'Thợ đã có lịch hẹn khác trùng hoặc cách dưới 15 phút so với thời gian này.',
};

export const JOB_SORT_OPTIONS: { value: JobSort; label: string }[] = [
  { value: 'RECOMMENDED', label: 'Phù hợp nhất' },
  { value: 'NEWEST', label: 'Mới nhất' },
  { value: 'BUDGET_DESC', label: 'Ngân sách cao nhất' },
  { value: 'FEWEST_QUOTATIONS', label: 'Ít báo giá nhất' },
];

export const QUOTED_OPTIONS: { value: QuotedFilter; label: string }[] = [
  { value: 'ALL', label: 'Tất cả' },
  { value: 'NOT_QUOTED', label: 'Chưa báo giá' },
  { value: 'QUOTED', label: 'Đã báo giá' },
];

export const QUOTATION_SORT_OPTIONS: { value: QuotationSort; label: string }[] = [
  { value: 'RECOMMENDED', label: 'Phù hợp nhất' },
  { value: 'DISTANCE', label: 'Gần nhất' },
  { value: 'RATING', label: 'Đánh giá cao nhất' },
  { value: 'EXPERIENCE', label: 'Kinh nghiệm nhiều nhất' },
  { value: 'PRICE', label: 'Giá thấp nhất' },
  { value: 'APPOINTMENT', label: 'Hẹn sớm nhất' },
  { value: 'NEWEST', label: 'Gửi gần đây' },
];

export const DURATION_OPTIONS = [30, 60, 90, 120, 180, 240, 360, 480, 960, 1440, 2880];

export function formatDuration(minutes: number) {
  if (minutes >= 1440 && minutes % 1440 === 0) return `${minutes / 1440} ngày`;
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  if (hours === 0) return `${rest} phút`;
  return rest === 0 ? `${hours} giờ` : `${hours} giờ ${rest} phút`;
}

export function appointmentLabel(appointment: Pick<QuotationAppointment, 'date' | 'time'>) {
  return `${appointment.time.slice(0, 5)}, ${formatCalendarDate(appointment.date)}`;
}

export function formatRate(rate: number) {
  return `${new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 }).format(rate * 100)}%`;
}

/**
 * Preview of the server's calculation: commission on labor only, rounded half up to whole VND.
 * The server stores the authoritative amounts.
 */
export function estimatePricing(laborCost: number, materialCost: number, rate: number) {
  const bps = Math.round(rate * 10_000);
  const commissionAmount = Math.round((laborCost * bps) / 10_000);
  const estimatedTotal = laborCost + materialCost;
  return { estimatedTotal, commissionAmount, workerProceeds: estimatedTotal - commissionAmount };
}
