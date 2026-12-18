import { getApiError, getErrorMessage } from '@/features/auth/lib/error-messages';
import type { InvoiceStatus, Restriction, WithdrawalStatus } from '@/features/finance/types';

type Tone = 'default' | 'success' | 'warning' | 'destructive' | 'info' | 'muted';

export const INVOICE_STATUS: Record<InvoiceStatus, { label: string; tone: Tone }> = {
  UNPAID: { label: 'Chờ thanh toán', tone: 'warning' },
  PENDING_ONLINE: { label: 'Đang thanh toán VNPay', tone: 'info' },
  PENDING_CASH: { label: 'Chờ xác nhận tiền mặt', tone: 'info' },
  PAID: { label: 'Đã thanh toán', tone: 'success' },
  DISPUTED: { label: 'Đang tranh chấp', tone: 'destructive' },
  WAIVED: { label: 'Không phải thanh toán', tone: 'muted' },
};

export const METHOD_LABEL: Record<string, string> = {
  VNPAY: 'VNPay',
  CASH: 'Tiền mặt',
};

export const ATTEMPT_STATUS: Record<string, string> = {
  PENDING: 'Đang chờ kết quả',
  SUCCEEDED: 'Thành công',
  FAILED: 'Thất bại',
  CANCELLED: 'Đã hủy',
  EXPIRED: 'Hết hạn',
  MISMATCHED: 'Sai lệch số tiền',
};

export const CASH_STATUS: Record<string, string> = {
  AWAITING: 'Chờ hai bên xác nhận',
  MISMATCH: 'Số tiền hai bên xác nhận không khớp',
  CONFIRMED: 'Đã xác nhận',
  REJECTED: 'Không được ghi nhận',
  CANCELLED: 'Đã hủy',
};

export const REFUND_STATUS: Record<string, { label: string; tone: Tone }> = {
  PENDING: { label: 'Chờ xử lý', tone: 'warning' },
  PROCESSING: { label: 'Đang xử lý', tone: 'info' },
  AWAITING_CONFIRMATION: { label: 'Chờ xác nhận', tone: 'info' },
  COMPLETED: { label: 'Hoàn tất', tone: 'success' },
  FAILED: { label: 'Thất bại', tone: 'destructive' },
};

export const WITHDRAWAL_STATUS: Record<WithdrawalStatus, { label: string; tone: Tone }> = {
  REQUESTED: { label: 'Chờ duyệt', tone: 'warning' },
  APPROVED: { label: 'Đã duyệt', tone: 'info' },
  PROCESSING: { label: 'Đang chuyển', tone: 'info' },
  UNCERTAIN: { label: 'Chưa rõ kết quả', tone: 'warning' },
  PAID: { label: 'Đã chuyển (mô phỏng)', tone: 'success' },
  REJECTED: { label: 'Bị từ chối', tone: 'destructive' },
  CANCELLED: { label: 'Đã hủy', tone: 'muted' },
  FAILED: { label: 'Thất bại', tone: 'destructive' },
};

export const BANK_STATUS: Record<string, { label: string; tone: Tone }> = {
  PENDING: { label: 'Chờ xác minh', tone: 'warning' },
  VERIFIED: { label: 'Đã xác minh', tone: 'success' },
  REJECTED: { label: 'Bị từ chối', tone: 'destructive' },
  REPLACED: { label: 'Đã thay thế', tone: 'muted' },
};

export const RESTRICTION_LABEL: Record<Restriction, string> = {
  WALLET_FROZEN: 'Ví đang bị tạm khóa',
  DEBT_LIMIT_REACHED: 'Công nợ đã chạm hạn mức',
  DEBT_OVERDUE: 'Có công nợ quá hạn',
  INSUFFICIENT_CAPACITY: 'Không đủ khả năng chi trả phí nền tảng cho việc mới',
};

export const TRANSACTION_TYPE: Record<string, string> = {
  ONLINE_PAYMENT: 'Khách thanh toán VNPay',
  CASH_COMMISSION: 'Phí nền tảng – khách trả tiền mặt',
  SETTLEMENT: 'Đối soát về số dư khả dụng',
  DEPOSIT: 'Nạp tiền ký quỹ',
  DEBT_REPAYMENT: 'Thanh toán công nợ',
  WITHDRAWAL_LOCK: 'Tạm khóa để rút tiền',
  WITHDRAWAL_RELEASE: 'Hoàn lại tiền rút',
  WITHDRAWAL_PAYOUT: 'Rút tiền (mô phỏng)',
  REFUND: 'Hoàn tiền cho khách',
  EXCESS_PAYMENT: 'Khoản thanh toán thừa',
  EXCESS_REFUND: 'Hoàn khoản thanh toán thừa',
  DISPUTE_HOLD: 'Tạm giữ do tranh chấp',
  DISPUTE_RELEASE: 'Giải phóng tiền tạm giữ',
  ADMIN_ADJUSTMENT: 'Điều chỉnh bởi quản trị viên',
  DEPOSIT_REFUND: 'Hoàn tiền ký quỹ',
};

export const DEBT_KIND: Record<string, string> = {
  COMMISSION: 'Phí nền tảng (tiền mặt)',
  REFUND_SHORTFALL: 'Thiếu hụt khi hoàn tiền',
  ADJUSTMENT: 'Điều chỉnh',
};

export function transactionLabel(type: string) {
  return TRANSACTION_TYPE[type] ?? type;
}

const vnd = new Intl.NumberFormat('vi-VN');

/** "1.250.000 ₫"; a sign is added for non-zero deltas when `signed`. */
export function money(value: number, signed = false) {
  const text = `${vnd.format(Math.abs(value))} ₫`;
  if (value < 0) return `−${text}`;
  return signed && value > 0 ? `+${text}` : text;
}

export function percent(rate: number) {
  return `${(rate * 100).toLocaleString('vi-VN', { maximumFractionDigits: 2 })}%`;
}

/** Parses "1.250.000" / "1250000" into an integer amount, or NaN. */
export function parseAmount(text: string) {
  const digits = text.replace(/[.\s₫,]/g, '');
  return /^\d{1,12}$/.test(digits) ? Number(digits) : Number.NaN;
}

/** The first server-provided field message (already Vietnamese), else the code message. */
export function financeError(error: unknown) {
  const fields = getApiError(error)?.fieldErrors;
  const first = fields ? Object.values(fields)[0] : undefined;
  if (
    typeof first === 'string' &&
    first &&
    getApiError(error)?.code !== 'WORKER_FINANCIALLY_RESTRICTED'
  ) {
    return first;
  }
  return getErrorMessage(error);
}
