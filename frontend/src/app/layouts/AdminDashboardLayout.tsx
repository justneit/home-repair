import { Outlet, useLocation } from 'react-router';
import { AppShell } from '@/features/auth/components/AppShell';
import { AdminSidebar } from './AdminSidebar';

export function AdminDashboardLayout() {
  const { pathname } = useLocation();
  return (
    <AppShell sidebar={<AdminSidebar key={pathname} />}>
      <Outlet />
    </AppShell>
  );
}
