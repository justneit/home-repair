import type {
  DocumentType,
  VerificationAction,
  VerificationStatus,
} from '@/features/worker-verification/types/verification';

export const STATUS_LABEL: Record<VerificationStatus, string> = {
  UNVERIFIED: 'Chưa xác minh',
  PENDING: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  REJECTED: 'Bị từ chối',
  REVOKED: 'Đã thu hồi',
};

export const DOCUMENT_LABEL: Record<DocumentType, string> = {
  PROFILE_PHOTO: 'Ảnh đại diện',
  ID_CARD_FRONT: 'CCCD mặt trước',
  ID_CARD_BACK: 'CCCD mặt sau',
  PORTRAIT: 'Ảnh chân dung',
  CERTIFICATE: 'Chứng chỉ nghề',
};

export const ACTION_LABEL: Record<VerificationAction, string> = {
  SUBMITTED: 'Gửi hồ sơ',
  APPROVED: 'Duyệt hồ sơ',
  REJECTED: 'Từ chối hồ sơ',
  REVOKED: 'Thu hồi xác minh',
};

const dateTime = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeStyle: 'short' });
const dateOnly = new Intl.DateTimeFormat('vi-VN', { dateStyle: 'medium', timeZone: 'UTC' });

export function formatDateTime(value: string | null | undefined): string {
  return value ? dateTime.format(new Date(value)) : '—';
}

/** Formats a calendar date (yyyy-MM-dd) without shifting it by the local time zone. */
export function formatDate(value: string | null | undefined): string {
  return value ? dateOnly.format(new Date(`${value}T00:00:00Z`)) : '—';
}

export function formatFileSize(bytes: number): string {
  if (bytes < 1024 * 1024) return `${Math.max(1, Math.round(bytes / 1024))} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}
