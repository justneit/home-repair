import { Outlet } from 'react-router';
import { AppShell } from '@/features/auth/components/AppShell';
import { ADMIN_NAV } from '@/pages/admin/admin-nav';

export function AdminDashboardLayout() {
  return (
    <AppShell nav={ADMIN_NAV} homePath="/admin">
      <Outlet />
    </AppShell>
  );
}
