import { Outlet, useLocation } from 'react-router';
import { AppShell } from '@/features/auth/components/AppShell';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { WORKER_VERIFICATION_PATH, getRoleHome } from '@/features/auth/lib/role-routes';
import { WorkerSidebar } from './WorkerSidebar';

export function WorkerDashboardLayout() {
  const { user } = useAuth();
  const { pathname } = useLocation();

  return (
    <AppShell
      sidebar={
        <WorkerSidebar
          key={pathname}
          approved={user?.workerVerificationStatus === 'APPROVED'}
          homePath={user ? getRoleHome(user) : WORKER_VERIFICATION_PATH}
        />
      }
    >
      <Outlet />
    </AppShell>
  );
}
