import type {
  DocumentType,
  EkycIssue,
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
  FACE_PHOTO: 'Ảnh khuôn mặt chụp trực tiếp',
  FACE_VIDEO: 'Video khuôn mặt',
  CERTIFICATE: 'Chứng chỉ nghề',
};

export const ACTION_LABEL: Record<VerificationAction, string> = {
  SUBMITTED: 'Gửi hồ sơ',
  APPROVED: 'Duyệt hồ sơ',
  REJECTED: 'Từ chối hồ sơ',
  REVOKED: 'Thu hồi xác minh',
};

export const EKYC_ISSUE_LABEL: Record<EkycIssue, string> = {
  ID_FRONT_UNREADABLE: 'Không đọc đủ thông tin trên CCCD mặt trước',
  ID_BACK_UNREADABLE: 'Không nhận ra CCCD mặt sau',
  LOW_OCR_CONFIDENCE: 'Chữ trên CCCD khó đọc, thông tin đọc được có thể sai',
  NAME_MISMATCH: 'Họ tên trên CCCD khác với họ tên đã khai',
  DATE_OF_BIRTH_MISMATCH: 'Ngày sinh trên CCCD khác với ngày sinh đã khai',
  EXPIRY_UNKNOWN: 'Không đọc được ngày hết hạn của CCCD',
  ID_EXPIRED: 'CCCD đã hết hạn',
  ID_USED_BY_ANOTHER_WORKER: 'Số CCCD đã được dùng trong hồ sơ của thợ khác',
  ID_NOT_GENUINE: 'Ảnh CCCD có dấu hiệu không chụp từ thẻ thật',
  ID_GENUINENESS_UNKNOWN: 'Chưa kiểm tra được CCCD là thật hay giả',
  ID_SUSPICIOUS: 'CCCD có dấu hiệu bị chỉnh sửa, cắt góc, photo hoặc chụp lại',
  ID_SIDES_DIFFER: 'Thông tin mặt trước và mặt sau CCCD không khớp nhau',
  FACE_PHOTO_UNUSABLE: 'Ảnh khuôn mặt không đủ rõ để kiểm tra',
  LIVENESS_UNCERTAIN: 'Chưa chắc chắn ảnh khuôn mặt chụp từ người thật',
  NOT_LIVE: 'Ảnh khuôn mặt có dấu hiệu không chụp từ người thật',
  FACE_NOT_COMPARED: 'Không so được khuôn mặt chụp trực tiếp với ảnh trên CCCD',
  FACE_MISMATCH: 'Khuôn mặt chụp trực tiếp không khớp với ảnh trên CCCD',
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
