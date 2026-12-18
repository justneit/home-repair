import {
  CalendarDays,
  FileText,
  LayoutGrid,
  Search,
  Settings,
  ShieldCheck,
  UserRound,
  Wallet,
  Star,
  Gavel,
} from 'lucide-react';

export const WORKER_NAV = [
  { to: '/worker', label: 'Tổng quan', end: true, icon: LayoutGrid, approvedOnly: true },
  { to: '/worker/reviews', label: 'Đánh giá', icon: Star, approvedOnly: true },
  { to: '/worker/jobs', label: 'Tìm việc', icon: Search, approvedOnly: true },
  { to: '/worker/quotations', label: 'Báo giá của tôi', icon: FileText, approvedOnly: true },
  { to: '/worker/bookings', label: 'Lịch hẹn', icon: CalendarDays, approvedOnly: true },
  { to: '/worker/wallet', label: 'Ví & thu nhập', icon: Wallet, approvedOnly: true },
  { to: '/worker/disputes', label: 'Khiếu nại', icon: Gavel, approvedOnly: true },
  { to: '/worker/profile', label: 'Hồ sơ của tôi', icon: UserRound },
  { to: '/worker/verification', label: 'Xác minh', icon: ShieldCheck },
  { to: '/worker/settings', label: 'Cài đặt', icon: Settings },
];
