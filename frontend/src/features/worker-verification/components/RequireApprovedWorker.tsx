import { Navigate, Outlet } from 'react-router';
import { WORKER_VERIFICATION_PATH } from '@/features/auth/lib/role-routes';
import { useAuth } from '@/features/auth/hooks/useAuth';

/**
 * Worker pages for service providers: workers who are not APPROVED go to their verification page.
 * This only guides the UI; the backend checks the current status on every request.
 */
export function RequireApprovedWorker() {
  const { user } = useAuth();
  if (user?.role === 'WORKER' && user.workerVerificationStatus !== 'APPROVED') {
    return <Navigate to={WORKER_VERIFICATION_PATH} replace />;
  }
  return <Outlet />;
}
