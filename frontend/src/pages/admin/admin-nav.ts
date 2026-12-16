import type { NavItem } from '@/features/auth/components/AppShell';

export const ADMIN_NAV: NavItem[] = [
  { to: '/admin', label: 'Tổng quan', end: true },
  { to: '/admin/worker-verifications', label: 'Duyệt hồ sơ thợ' },
  { to: '/admin/chat-disputes', label: 'Tranh chấp dịch vụ' },
  { to: '/admin/service-categories', label: 'Danh mục dịch vụ' },
];
