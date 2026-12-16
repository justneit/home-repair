import { Navigate, Outlet, useLocation } from 'react-router';
import { FullPageLoader } from '@/features/auth/components/FullPageLoader';
import type { LoginLocationState } from '@/features/auth/components/LoginForm';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { resolvePostLoginRedirect } from '@/features/auth/lib/role-routes';
import type { Role } from '@/features/auth/types/auth';

/**
 * Renders child routes only for authenticated users with one of the allowed roles. Nothing
 * protected is rendered until session restoration has finished.
 */
export function ProtectedRoute({ allowedRoles }: { allowedRoles: Role[] }) {
  const { status, user, passwordChangedEmail } = useAuth();
  const location = useLocation();

  if (status === 'initializing') {
    return <FullPageLoader />;
  }
  if (!user) {
    const state: LoginLocationState = {
      from: location.pathname + location.search + location.hash,
      ...(passwordChangedEmail && { email: passwordChangedEmail, passwordChanged: true }),
    };
    return <Navigate to="/login" replace state={state} />;
  }
  if (!allowedRoles.includes(user.role)) {
    return <Navigate to="/403" replace />;
  }
  return <Outlet />;
}

/** Login/registration pages: signed-in users are sent to their page (or the page they wanted). */
export function GuestRoute() {
  const { status, user } = useAuth();
  const location = useLocation();

  if (status === 'initializing') {
    return <FullPageLoader />;
  }
  if (user) {
    const from = (location.state as LoginLocationState | null)?.from;
    return <Navigate to={resolvePostLoginRedirect(from, user)} replace />;
  }
  return <Outlet />;
}
