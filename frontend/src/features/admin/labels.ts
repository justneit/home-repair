import type { Unit } from '@/features/admin/api';
import { money } from '@/features/finance/labels';

type Tone = 'default' | 'success' | 'warning' | 'destructive' | 'info' | 'muted';

export const ROLE_LABEL: Record<string, string> = {
  CUSTOMER: 'Khách hàng',
  WORKER: 'Thợ',
  ADMIN: 'Quản trị viên',
  SYSTEM: 'Hệ thống',
};

export const ACCOUNT_STATUS: Record<string, { label: string; tone: Tone }> = {
  ACTIVE: { label: 'Đang hoạt động', tone: 'success' },
  SUSPENDED: { label: 'Tạm khóa', tone: 'destructive' },
  INACTIVE: { label: 'Chưa kích hoạt', tone: 'muted' },
};

export const VERIFICATION_STATUS: Record<string, { label: string; tone: Tone }> = {
  UNVERIFIED: { label: 'Chưa gửi hồ sơ', tone: 'muted' },
  PENDING: { label: 'Chờ duyệt', tone: 'warning' },
  APPROVED: { label: 'Đã xác minh', tone: 'success' },
  REJECTED: { label: 'Bị từ chối', tone: 'destructive' },
  REVOKED: { label: 'Đã thu hồi', tone: 'destructive' },
};

export const AVAILABILITY_LABEL: Record<string, string> = {
  AVAILABLE: 'Sẵn sàng nhận việc',
  UNAVAILABLE: 'Tạm ngưng nhận việc',
};

export const REQUEST_STATUS: Record<string, string> = {
  OPEN: 'Đang nhận báo giá',
  ASSIGNED: 'Đã chọn thợ',
  IN_PROGRESS: 'Đang thực hiện',
  AWAITING_PAYMENT: 'Chờ thanh toán',
  COMPLETED: 'Hoàn tất',
  EXPIRED: 'Đã hết hạn',
  WORKER_CANCELLED: 'Chờ khách tìm thợ khác',
  CANCELLED: 'Đã hủy',
  TERMINATED: 'Đã dừng',
  DISPUTED: 'Đang khiếu nại',
};

export const ACCOUNT_ACTION_LABEL: Record<string, string> = {
  SUSPENDED: 'Tạm khóa tài khoản',
  RESTORED: 'Khôi phục tài khoản',
  WARNING: 'Cảnh báo',
};

export const DISPUTE_CATEGORY: Record<string, string> = {
  LATE_ARRIVAL: 'Thợ đến trễ',
  NO_SHOW: 'Không đến / vắng mặt',
  POOR_QUALITY: 'Chất lượng kém',
  INCOMPLETE_SERVICE: 'Dịch vụ chưa hoàn thành',
  UNAUTHORIZED_CHARGE: 'Thu phí không được đồng ý',
  PROPERTY_DAMAGE: 'Hư hỏng tài sản',
  PAYMENT_REFUSAL: 'Khách hàng không thanh toán',
  CASH_PAYMENT: 'Bất đồng tiền mặt',
  REFUND: 'Bất đồng hoàn tiền',
  INAPPROPRIATE_BEHAVIOR: 'Hành vi không phù hợp',
  OTHER: 'Khác',
};

export const DISPUTE_STATUS: Record<string, { label: string; tone: Tone }> = {
  OPEN: { label: 'Mới tiếp nhận', tone: 'warning' },
  UNDER_REVIEW: { label: 'Đang xem xét', tone: 'info' },
  AWAITING_EVIDENCE: { label: 'Chờ bổ sung bằng chứng', tone: 'warning' },
  RESOLVED: { label: 'Đã có kết luận', tone: 'success' },
  CLOSED: { label: 'Đã đóng', tone: 'muted' },
  WITHDRAWN: { label: 'Đã rút', tone: 'muted' },
};

export const DISPUTE_OUTCOME: Record<string, string> = {
  UPHELD: 'Chấp nhận khiếu nại',
  PARTIALLY_UPHELD: 'Chấp nhận một phần',
  DISMISSED: 'Bác bỏ khiếu nại',
};

export const ENTRY_KIND: Record<string, string> = {
  SUBMITTED: 'Nội dung khiếu nại',
  STATEMENT: 'Trình bày / bằng chứng',
  EVIDENCE_REQUEST: 'Yêu cầu bổ sung',
  ADMIN_NOTE: 'Ghi chú nội bộ',
  STATUS_CHANGE: 'Cập nhật trạng thái',
  RESOLUTION: 'Kết luận',
};

export const BOOKING_DECISION: Record<string, { label: string; hint: string }> = {
  RESUME: {
    label: 'Tiếp tục / khắc phục dịch vụ',
    hint: 'Thợ quay lại thực hiện hoặc sửa lại; lịch trở về trạng thái đang làm.',
  },
  SETTLE: {
    label: 'Chốt số tiền phải trả',
    hint: 'Kết thúc dịch vụ với số tiền công và vật tư do quản trị viên xác định (0 = miễn phí).',
  },
  TERMINATE: {
    label: 'Chấp thuận dừng dịch vụ',
    hint: 'Dừng dịch vụ, không phát sinh thanh toán.',
  },
  CANCEL: {
    label: 'Hủy lịch (trước khi thực hiện)',
    hint: 'Hủy lịch đã xác nhận; yêu cầu được mở lại cho khách hàng.',
  },
};

export const PAYMENT_DECISION: Record<string, string> = {
  PAYABLE: 'Giữ nguyên số tiền phải trả',
  ADJUSTED: 'Điều chỉnh số tiền phải trả',
  WAIVED: 'Miễn thanh toán',
  RELEASED: 'Giải phóng tiền cho thợ',
  REFUNDED: 'Hoàn tiền cho khách hàng (toàn bộ hoặc một phần)',
};

export const AUDIT_CATEGORY: Record<string, string> = {
  ACCOUNT: 'Tài khoản',
  VERIFICATION: 'Xác minh thợ',
  CATEGORY: 'Danh mục dịch vụ',
  BOOKING: 'Lịch dịch vụ',
  DISPUTE: 'Khiếu nại',
  FINANCE: 'Tài chính',
  REVIEW: 'Kiểm duyệt đánh giá',
  POLICY: 'Chính sách / cài đặt',
  EVIDENCE: 'Truy cập dữ liệu hạn chế',
};

export const SETTING_LABEL: Record<string, { label: string; hint: string }> = {
  REVIEW_SUBMISSION_DAYS: {
    label: 'Thời hạn gửi đánh giá',
    hint: 'Số ngày sau khi hoàn tất khách hàng còn được gửi đánh giá.',
  },
  REVIEW_EDIT_DAYS: {
    label: 'Thời hạn sửa đánh giá',
    hint: 'Số ngày sau khi gửi khách hàng còn được sửa đánh giá.',
  },
  CHAT_COMPLETION_GRACE_HOURS: {
    label: 'Thời gian nhắn tin sau hoàn tất',
    hint: 'Số giờ hai bên còn nhắn tin được sau khi lịch kết thúc.',
  },
  CHAT_HISTORY_DAYS: {
    label: 'Thời gian xem lại lịch sử chat',
    hint: 'Số ngày người dùng còn xem được tin nhắn sau khi kết thúc.',
  },
  CHAT_PURGE_DAYS: {
    label: 'Thời gian lưu trữ tin nhắn',
    hint: 'Sau thời gian này tin nhắn bị xóa, trừ khi đang bị giữ do khiếu nại.',
  },
  CHAT_SEND_LIMIT_PER_MINUTE: {
    label: 'Giới hạn gửi tin mỗi phút',
    hint: 'Số tin nhắn tối đa một người gửi trong một phút.',
  },
  DISPUTE_FILING_DAYS: {
    label: 'Thời hạn gửi khiếu nại',
    hint: 'Số ngày sau khi lịch kết thúc còn được mở khiếu nại.',
  },
  DISPUTE_EVIDENCE_DAYS: {
    label: 'Thời hạn bổ sung bằng chứng',
    hint: 'Số ngày người dùng có để trả lời yêu cầu bổ sung.',
  },
};

export const SETTING_GROUP: Record<string, string> = {
  REVIEW: 'Đánh giá',
  CHAT: 'Tin nhắn',
  DISPUTE: 'Khiếu nại',
};

export const SETTING_UNIT: Record<string, string> = {
  DAYS: 'ngày',
  HOURS: 'giờ',
  COUNT: 'lần',
};

const number = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 });

/** Formats a report value by unit; a missing ratio is shown as an em dash, never 0. */
export function formatValue(value: number | string | null | undefined, unit: Unit) {
  if (value === null || value === undefined || value === '') return '—';
  if (typeof value === 'string') return value;
  switch (unit) {
    case 'VND':
      return money(value);
    case 'PERCENT':
      return `${number.format(value)}%`;
    case 'HOURS':
      return `${number.format(value)} giờ`;
    case 'RATING':
      return `${number.format(value)}★`;
    default:
      return number.format(value);
  }
}

/** Change against the previous period, as a signed percentage (or points for percentages). */
export function change(value: number | null, previous: number | null, unit: Unit) {
  if (value === null || previous === null) return null;
  if (unit === 'PERCENT') {
    const diff = Math.round((value - previous) * 10) / 10;
    return {
      text: `${diff > 0 ? '+' : ''}${number.format(diff)} điểm %`,
      direction: Math.sign(diff),
    };
  }
  if (previous === 0) {
    return value === 0
      ? { text: 'Không đổi', direction: 0 }
      : { text: 'Mới phát sinh', direction: 1 };
  }
  const ratio = Math.round(((value - previous) / Math.abs(previous)) * 1000) / 10;
  return { text: `${ratio > 0 ? '+' : ''}${number.format(ratio)}%`, direction: Math.sign(ratio) };
}

export function label<T extends string>(
  map: Record<string, T | { label: string }>,
  key: string | null,
) {
  if (!key) return '—';
  const value = map[key];
  if (!value) return key;
  return typeof value === 'string' ? value : value.label;
}

export function toneOf(map: Record<string, { tone: Tone }>, key: string | null): Tone {
  return (key && map[key]?.tone) || 'muted';
}

export function vietnamDate(offsetDays = 0, now = new Date()) {
  const shifted = new Date(now.getTime() + 7 * 3600_000 + offsetDays * 86_400_000);
  return shifted.toISOString().slice(0, 10);
}
