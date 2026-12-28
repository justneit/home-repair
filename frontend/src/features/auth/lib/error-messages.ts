import { isAxiosError } from 'axios';
import type { ApiErrorResponse } from '@/features/auth/types/auth';

const MESSAGES: Record<string, string> = {
  INVALID_CREDENTIALS: 'Email hoặc mật khẩu không đúng.',
  ACCOUNT_INACTIVE: 'Tài khoản của bạn hiện không hoạt động. Vui lòng liên hệ quản trị viên.',
  ACCOUNT_SUSPENDED: 'Tài khoản của bạn đã bị tạm khóa. Vui lòng liên hệ quản trị viên.',
  EMAIL_ALREADY_EXISTS: 'Email này đã được sử dụng.',
  PHONE_NUMBER_ALREADY_EXISTS: 'Số điện thoại này đã được sử dụng.',
  VALIDATION_ERROR: 'Thông tin chưa hợp lệ. Vui lòng kiểm tra lại.',
  EMAIL_NOT_VERIFIED:
    'Email chưa được xác thực hoặc mã xác thực đã hết hạn. Vui lòng xác thực lại.',
  VERIFICATION_CODE_INVALID: 'Mã xác thực không đúng.',
  VERIFICATION_CODE_EXPIRED: 'Mã xác thực đã hết hạn. Vui lòng gửi lại mã mới.',
  VERIFICATION_CODE_ATTEMPTS_EXCEEDED: 'Bạn đã nhập sai quá nhiều lần. Vui lòng gửi lại mã mới.',
  VERIFICATION_CODE_RATE_LIMITED: 'Bạn yêu cầu mã quá nhanh. Vui lòng đợi một lát rồi thử lại.',
  EMAIL_DELIVERY_FAILED: 'Không gửi được email. Vui lòng kiểm tra địa chỉ email hoặc thử lại sau.',
  GOOGLE_LOGIN_UNAVAILABLE: 'Đăng nhập bằng Google hiện không khả dụng.',
  GOOGLE_TOKEN_INVALID: 'Đăng nhập bằng Google không thành công. Vui lòng thử lại.',
  GOOGLE_ACCOUNT_NOT_ALLOWED:
    'Đăng nhập bằng Google chỉ dành cho tài khoản khách hàng. Vui lòng đăng nhập bằng email và mật khẩu.',
  INVALID_ORIGIN: 'Yêu cầu không hợp lệ. Vui lòng tải lại trang và thử lại.',
  UNAUTHORIZED: 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
  FORBIDDEN: 'Bạn không có quyền thực hiện thao tác này.',
  NOT_FOUND: 'Không tìm thấy dữ liệu yêu cầu.',
  MALFORMED_REQUEST: 'Yêu cầu không hợp lệ. Vui lòng thử lại.',
  FILE_TOO_LARGE: 'Tệp tải lên quá lớn. Mỗi ảnh tối đa 5 MB.',
  WORKER_VERIFICATION_REQUIRED: 'Hồ sơ thợ của bạn cần được duyệt để sử dụng chức năng này.',
  VERIFICATION_STATUS_CONFLICT:
    'Trạng thái hồ sơ đã thay đổi, thao tác không còn hợp lệ. Vui lòng tải lại trang.',
  SERVICE_CATEGORY_NAME_EXISTS: 'Tên danh mục đã tồn tại.',
  SERVICE_REQUEST_HAS_ACTIVE_QUOTATIONS:
    'Yêu cầu đã có báo giá nên không thể chỉnh sửa. Bạn có thể hủy và đăng yêu cầu mới.',
  QUOTATION_STATUS_CONFLICT:
    'Báo giá đã thay đổi trạng thái nên không thể thực hiện thao tác này. Vui lòng tải lại trang.',
  QUOTATION_ALREADY_SUBMITTED: 'Bạn đã gửi báo giá cho yêu cầu này. Hãy chỉnh sửa báo giá hiện có.',
  QUOTATION_CHANGED: 'Thợ vừa cập nhật báo giá. Vui lòng xem lại giá mới trước khi chọn.',
  QUOTATION_WORKER_INELIGIBLE: 'Thợ này hiện không thể nhận việc. Vui lòng chọn báo giá khác.',
  WORKER_UNAVAILABLE: 'Bạn đang tạm ngừng nhận việc. Hãy bật nhận việc trong hồ sơ để gửi báo giá.',
  SERVICE_REQUEST_STATUS_CONFLICT:
    'Yêu cầu đã thay đổi trạng thái nên không thể thực hiện thao tác này. Vui lòng tải lại trang.',
  BOOKING_STATUS_CONFLICT:
    'Lịch hẹn vừa thay đổi trạng thái nên không thể thực hiện thao tác này. Thông tin mới nhất đã được tải lại.',
  BOOKING_SCHEDULE_CONFLICT:
    'Thời gian này trùng với một lịch hẹn khác của thợ. Vui lòng chọn thời gian khác.',
  BOOKING_ADJUSTMENT_PENDING:
    'Đang có đề xuất điều chỉnh giá chờ khách hàng phản hồi. Vui lòng xử lý đề xuất đó trước.',
  BOOKING_RESCHEDULE_PENDING:
    'Đang có đề xuất đổi lịch chờ phản hồi. Vui lòng xử lý đề xuất đó trước.',
  BOOKING_CODE_INVALID:
    'Mã đến nơi sai hoặc đã hết hạn. Sau 5 lần sai, hãy chờ hết 15 phút để yêu cầu mã mới.',
  SERVICE_REQUEST_DUPLICATE:
    'Bạn đã có yêu cầu cùng nội dung tại địa chỉ này. Nếu đây là việc khác, hãy mô tả rõ vị trí hoặc thiết bị cần sửa.',
  SERVICE_REQUEST_EXPIRED: 'Yêu cầu đã hết hạn tìm thợ. Khách hàng có thể mở lại yêu cầu.',
  CUSTOMER_PAYMENT_OVERDUE:
    'Bạn có hóa đơn quá hạn 72 giờ. Vui lòng thanh toán trước khi đặt lịch mới.',
  QUOTATION_EXPIRED: 'Báo giá hết hạn. Hãy chọn báo giá khác hoặc chờ báo giá mới.',
  WORKER_HAS_OPEN_BOOKINGS:
    'Hãy xử lý lịch hẹn, tranh chấp và khoản thanh toán đang chờ của thợ trước khi thu hồi.',
  BOOKING_ACTION_TOO_EARLY: 'Chưa đến thời điểm có thể thực hiện thao tác này.',
  GEOCODING_UNAVAILABLE: 'Chưa tra cứu được địa chỉ. Bạn vẫn có thể tự đặt ghim trên bản đồ.',
  GEOCODING_RATE_LIMITED: 'Bạn tìm kiếm quá nhanh. Vui lòng đợi một lát rồi thử lại.',
  WORKER_FINANCIALLY_RESTRICTED:
    'Ví của bạn đang bị hạn chế (công nợ quá hạn, vượt hạn mức hoặc không đủ khả năng chi trả phí nền tảng). Hãy nạp tiền hoặc thanh toán công nợ trong mục Ví.',
  PAYMENT_STATUS_CONFLICT:
    'Trạng thái thanh toán vừa thay đổi nên không thể thực hiện thao tác này. Thông tin mới nhất đã được tải lại.',
  PAYMENT_ONLINE_PENDING:
    'Đang có một giao dịch VNPay chưa có kết quả. Vui lòng hoàn tất hoặc chờ giao dịch hết hạn.',
  FINANCE_STATUS_CONFLICT:
    'Trạng thái giao dịch vừa thay đổi nên không thể thực hiện thao tác này. Vui lòng tải lại trang.',
  INSUFFICIENT_BALANCE: 'Số dư không đủ để thực hiện giao dịch này.',
  BANK_ACCOUNT_NOT_VERIFIED: 'Tài khoản ngân hàng của bạn cần được quản trị viên xác minh trước.',
  WALLET_FROZEN: 'Ví của bạn đang tạm khóa. Vui lòng liên hệ quản trị viên.',
  PAYMENT_PROVIDER_UNAVAILABLE: 'Cổng thanh toán VNPay đang không phản hồi. Vui lòng thử lại sau.',
};

const NETWORK_ERROR = 'Không thể kết nối đến máy chủ. Vui lòng thử lại sau.';
const UNKNOWN_ERROR = 'Đã có lỗi xảy ra. Vui lòng thử lại.';

export function getApiError(error: unknown): ApiErrorResponse | undefined {
  if (isAxiosError<ApiErrorResponse>(error) && typeof error.response?.data?.code === 'string') {
    return error.response.data;
  }
  return undefined;
}

/** User-facing Vietnamese message for an API error. */
export function getErrorMessage(error: unknown): string {
  const apiError = getApiError(error);
  if (apiError) {
    return MESSAGES[apiError.code] ?? UNKNOWN_ERROR;
  }
  if (isAxiosError(error) && !error.response) {
    return NETWORK_ERROR;
  }
  return UNKNOWN_ERROR;
}
