import { Menu, X } from 'lucide-react';
import { useId, useState } from 'react';
import { NavLink } from 'react-router';
import { BrandLogo } from '@/components/BrandLogo';
import { Button } from '@/components/ui/button';
import { WorkspaceLogout } from '@/features/auth/components/AppShell';
import { NotificationBell } from '@/features/notifications/Notifications';
import { cn } from '@/lib/utils';
import { ADMIN_NAV_GROUPS } from '@/pages/admin/admin-nav';

/** Grouped navigation of the administration area (same frame as the worker sidebar). */
export function AdminSidebar() {
  const [expanded, setExpanded] = useState(false);
  const panelId = useId();

  return (
    <aside
      aria-label="Khu vực quản trị"
      className="border-b border-primary bg-primary px-4 text-primary-foreground lg:sticky lg:top-0 lg:flex lg:h-svh lg:flex-col lg:overflow-y-auto lg:border-r lg:border-b-0 lg:px-4 lg:pb-4"
    >
      <div className="flex min-h-16 items-center justify-between gap-1 lg:mb-4 lg:min-h-18 lg:border-b lg:border-primary-foreground/15">
        <BrandLogo to="/admin" inverted sidebar />
        <NotificationBell inverted sidebar />
        <Button
          variant="ghost"
          size="icon"
          aria-label={expanded ? 'Đóng menu quản trị' : 'Mở menu quản trị'}
          aria-expanded={expanded}
          aria-controls={panelId}
          onClick={() => setExpanded((open) => !open)}
          className="text-primary-foreground hover:bg-primary-hover hover:text-primary-foreground focus-visible:ring-highlight/60 lg:hidden"
        >
          {expanded ? <X aria-hidden="true" /> : <Menu aria-hidden="true" />}
        </Button>
      </div>
      <div
        id={panelId}
        className={cn('flex-1 flex-col gap-5 pb-4 lg:flex lg:pb-0', expanded ? 'flex' : 'hidden')}
      >
        <nav aria-label="Điều hướng quản trị" className="grid gap-4">
          {ADMIN_NAV_GROUPS.map((group) => (
            <div key={group.label} className="grid gap-1.5">
              <p className="px-2 text-xs font-medium text-primary-foreground/75 uppercase">
                {group.label}
              </p>
              <ul className="grid gap-1">
                {group.items.map(({ to, label, end, icon: Icon }) => (
                  <li key={to}>
                    <NavLink
                      to={to}
                      end={end}
                      onClick={() => setExpanded(false)}
                      className={({ isActive }) =>
                        cn(
                          'flex min-h-10 items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors outline-none focus-visible:ring-[3px] focus-visible:ring-highlight/60',
                          isActive
                            ? 'bg-highlight text-highlight-foreground'
                            : 'text-primary-foreground/90 hover:bg-primary-hover hover:text-primary-foreground',
                        )
                      }
                    >
                      <Icon className="size-4 shrink-0" aria-hidden="true" />
                      {label}
                    </NavLink>
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </nav>
        <WorkspaceLogout inverted className="mt-auto min-h-10 self-start" />
      </div>
    </aside>
  );
}
