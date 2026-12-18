import type { NavItem } from '@/features/auth/components/AppShell';

export const ADMIN_NAV: NavItem[] = [
  { to: '/admin', label: 'Tổng quan', end: true },
  { to: '/admin/reviews', label: 'Kiểm duyệt đánh giá' },
  { to: '/admin/worker-verifications', label: 'Duyệt hồ sơ thợ' },
  { to: '/admin/finance', label: 'Tài chính' },
  { to: '/admin/chat-disputes', label: 'Tranh chấp dịch vụ' },
  { to: '/admin/service-categories', label: 'Danh mục dịch vụ' },
];
