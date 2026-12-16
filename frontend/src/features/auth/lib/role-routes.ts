import type { AuthUser, Role } from '@/features/auth/types/auth';
import { CUSTOMER_PAGES } from '@/features/customer/customer-routes';
import { REQUEST_PATH_PATTERN } from '@/features/service-requests/request-routes';

export const WORKER_VERIFICATION_PATH = '/worker/verification';

export const ROLE_LABEL: Record<Role, string> = {
  CUSTOMER: 'Khách hàng',
  WORKER: 'Thợ sửa chữa',
  ADMIN: 'Quản trị viên',
};

type RoutingUser = Pick<AuthUser, 'role' | 'workerVerificationStatus'>;

export function getRoleHome(user: RoutingUser): string {
  if (user.role === 'CUSTOMER') return '/';
  if (user.role === 'ADMIN') return '/admin';
  return user.workerVerificationStatus === 'APPROVED' ? '/worker' : WORKER_VERIFICATION_PATH;
}

/** Return to an authorized internal page, preserving its query and fragment. */
export function resolvePostLoginRedirect(requested: unknown, user: RoutingUser): string {
  const home = getRoleHome(user);
  if (
    typeof requested !== 'string' ||
    !requested.startsWith('/') ||
    requested.startsWith('//') ||
    /[\\\s]/u.test(requested)
  ) {
    return home;
  }

  const base = 'https://homivo.invalid';
  const destination = new URL(requested, base);
  const { pathname } = destination;
  // Reject browser normalization of the path, including dot segments.
  if (destination.origin !== base || pathname !== requested.split(/[?#]/u, 1)[0]) return home;

  // React Router matches static segments case-insensitively and accepts trailing slashes.
  const path = pathname.toLowerCase().replace(/\/+$/u, '');
  if (user.role === 'CUSTOMER') {
    return Object.values(CUSTOMER_PAGES).some(({ to }) => to === path) ||
      REQUEST_PATH_PATTERN.test(path)
      ? requested
      : home;
  }
  return path === home || path.startsWith(`${home}/`) ? requested : home;
}
