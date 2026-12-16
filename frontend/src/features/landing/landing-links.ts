import { getRoleHome } from '@/features/auth/lib/role-routes';
import type { AuthUser } from '@/features/auth/types/auth';
import { CUSTOMER_PAGES } from '@/features/customer/customer-routes';
import { createRequestLink } from '@/features/service-requests/request-routes';

export const landingNav = [
  { to: '/services', label: 'Dịch vụ' },
  { to: '/#cach-hoat-dong', label: 'Cách hoạt động' },
  { to: '/#ve-homivo', label: 'Về Homivo' },
];

export function accountLink(user: AuthUser | null) {
  if (!user) return '/register?role=customer';
  return user.role === 'CUSTOMER' ? CUSTOMER_PAGES.profile.to : getRoleHome(user);
}

/** Request creation (guests may start the form); other roles go to their own area. */
export function newRequestLink(user: AuthUser | null, categoryId?: number) {
  return user && user.role !== 'CUSTOMER' ? getRoleHome(user) : createRequestLink(categoryId);
}
