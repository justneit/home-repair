import {
  BarChart3,
  CalendarDays,
  ClipboardCheck,
  ClipboardList,
  FileClock,
  Gavel,
  LayoutGrid,
  ListChecks,
  MessageSquareWarning,
  Settings2,
  Star,
  Users,
  Wallet,
  type LucideIcon,
} from 'lucide-react';

export interface AdminNavItem {
  to: string;
  label: string;
  icon: LucideIcon;
  end?: boolean;
}

export interface AdminNavGroup {
  label: string;
  items: AdminNavItem[];
}

/** Administration sections, grouped as in the operations handbook (docs/admin.md). */
export const ADMIN_NAV_GROUPS: AdminNavGroup[] = [
  {
    label: 'Tổng quan',
    items: [{ to: '/admin', label: 'Bảng điều khiển', icon: LayoutGrid, end: true }],
  },
  {
    label: 'Quản lý người dùng',
    items: [
      { to: '/admin/users', label: 'Người dùng', icon: Users },
      { to: '/admin/worker-verifications', label: 'Duyệt hồ sơ thợ', icon: ClipboardCheck },
    ],
  },
  {
    label: 'Vận hành dịch vụ',
    items: [
      { to: '/admin/service-requests', label: 'Yêu cầu dịch vụ', icon: ClipboardList },
      { to: '/admin/bookings', label: 'Lịch dịch vụ', icon: CalendarDays },
      { to: '/admin/disputes', label: 'Khiếu nại', icon: Gavel },
      { to: '/admin/chat-disputes', label: 'Bằng chứng tin nhắn', icon: MessageSquareWarning },
      { to: '/admin/reviews', label: 'Kiểm duyệt đánh giá', icon: Star },
      { to: '/admin/service-categories', label: 'Danh mục dịch vụ', icon: ListChecks },
    ],
  },
  {
    label: 'Quản lý tài chính',
    items: [{ to: '/admin/finance', label: 'Tài chính', icon: Wallet }],
  },
  {
    label: 'Báo cáo & phân tích',
    items: [{ to: '/admin/reports', label: 'Báo cáo', icon: BarChart3 }],
  },
  {
    label: 'Cài đặt & nhật ký',
    items: [
      { to: '/admin/settings', label: 'Cài đặt hệ thống', icon: Settings2 },
      { to: '/admin/audit-logs', label: 'Nhật ký quản trị', icon: FileClock },
    ],
  },
];
