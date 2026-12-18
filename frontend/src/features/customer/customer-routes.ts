export const CUSTOMER_PAGES = {
  profile: { to: '/customer/profile', label: 'Hồ sơ cá nhân' },
  addresses: { to: '/customer/addresses', label: 'Địa chỉ của tôi' },
  requests: { to: '/customer/requests', label: 'Yêu cầu sửa chữa' },
  bookings: { to: '/customer/bookings', label: 'Lịch hẹn' },
  reviews: { to: '/customer/reviews', label: 'Đánh giá của tôi' },
  payments: { to: '/customer/payments', label: 'Thanh toán' },
  disputes: { to: '/customer/disputes', label: 'Khiếu nại' },
  messages: { to: '/customer/messages', label: 'Tin nhắn' },
  notifications: { to: '/customer/notifications', label: 'Thông báo' },
  settings: { to: '/customer/settings', label: 'Cài đặt tài khoản' },
} as const;

export const ACCOUNT_MENU = [
  CUSTOMER_PAGES.profile,
  CUSTOMER_PAGES.addresses,
  CUSTOMER_PAGES.requests,
  CUSTOMER_PAGES.bookings,
  CUSTOMER_PAGES.payments,
  CUSTOMER_PAGES.disputes,
  CUSTOMER_PAGES.reviews,
  CUSTOMER_PAGES.settings,
];
