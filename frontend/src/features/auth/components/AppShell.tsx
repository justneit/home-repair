import { Loader2, LogOut } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { NavLink } from 'react-router';
import { BrandLogo } from '@/components/BrandLogo';
import { Button } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { NotificationBell } from '@/features/notifications/Notifications';
import { ROLE_LABEL } from '@/features/auth/lib/role-routes';
import { cn } from '@/lib/utils';

export interface NavItem {
  to: string;
  label: string;
  /** Only highlight on an exact path match. */
  end?: boolean;
}

type AppShellProps =
  | {
      children: ReactNode;
      nav?: NavItem[];
      homePath?: string;
      marketplace?: never;
      sidebar?: ReactNode;
    }
  | {
      children: ReactNode;
      marketplace: { header: ReactNode; footer: ReactNode; className?: string };
      sidebar?: never;
    };

/** Shared page frame, with a dedicated workspace header by default. */
export function AppShell(props: AppShellProps) {
  const isAdmin = useAuth().user?.role === 'ADMIN';
  const { marketplace, sidebar } = props;

  return (
    <div
      className={cn(
        'flex min-h-svh flex-col bg-background',
        marketplace?.className,
        sidebar && 'lg:grid lg:grid-cols-[15rem_minmax(0,1fr)] lg:items-start',
      )}
    >
      <a
        href="#main-content"
        className="sr-only z-50 rounded-full bg-highlight px-4 py-2 text-sm font-semibold text-highlight-foreground focus:not-sr-only focus:fixed focus:top-3 focus:left-3"
      >
        Bỏ qua điều hướng
      </a>
      {marketplace
        ? marketplace.header
        : (sidebar ?? <WorkspaceHeader nav={props.nav} homePath={props.homePath} />)}
      <main
        id="main-content"
        tabIndex={-1}
        className={cn(
          'w-full min-w-0 flex-1 outline-none',
          !marketplace &&
            cn('mx-auto px-4 py-8 sm:px-6 sm:py-12', isAdmin ? 'max-w-7xl' : 'max-w-6xl'),
        )}
      >
        {props.children}
      </main>
      {marketplace?.footer}
    </div>
  );
}

function WorkspaceHeader({ nav = [], homePath = '/' }: { nav?: NavItem[]; homePath?: string }) {
  const { user } = useAuth();
  const isAdmin = user?.role === 'ADMIN';

  return (
    <header
      className={cn(
        'border-b',
        isAdmin ? 'border-primary bg-primary text-primary-foreground' : 'bg-card',
      )}
    >
      <div
        className={cn(
          'mx-auto flex h-16 items-center justify-between gap-4 px-4 sm:px-6',
          isAdmin ? 'max-w-7xl' : 'max-w-6xl',
        )}
      >
        <div className="flex min-w-0 items-center gap-3">
          <BrandLogo to={homePath} inverted={isAdmin} compactOnMobile />
          {user && (
            <span
              className={cn(
                'truncate rounded-full px-2.5 py-0.5 text-xs font-semibold',
                isAdmin ? 'bg-primary-foreground/10 text-primary-foreground' : 'bg-secondary',
              )}
            >
              {ROLE_LABEL[user.role]}
            </span>
          )}
        </div>
        <div className="flex items-center gap-2">
          <NotificationBell inverted={isAdmin} />
          <WorkspaceLogout inverted={isAdmin} />
        </div>
      </div>
      {nav.length > 0 && (
        <nav
          aria-label="Điều hướng chính"
          className={cn('mx-auto px-4 pb-3 sm:px-6', isAdmin ? 'max-w-7xl' : 'max-w-6xl')}
        >
          <ul className="flex gap-1.5 overflow-x-auto">
            {nav.map((item) => (
              <li key={item.to}>
                <NavLink
                  to={item.to}
                  end={item.end}
                  className={({ isActive }) =>
                    cn(
                      'inline-flex h-9 items-center rounded-full px-4 text-sm font-semibold whitespace-nowrap transition-colors outline-none focus-visible:ring-[3px]',
                      isAdmin ? 'focus-visible:ring-highlight/60' : 'focus-visible:ring-ring/40',
                      isActive
                        ? 'bg-highlight text-highlight-foreground'
                        : isAdmin
                          ? 'text-primary-foreground/75 hover:bg-primary-hover hover:text-primary-foreground'
                          : 'text-muted-foreground hover:bg-accent hover:text-foreground',
                    )
                  }
                >
                  {item.label}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
      )}
    </header>
  );
}

export function WorkspaceLogout({
  inverted = false,
  className,
}: {
  inverted?: boolean;
  className?: string;
}) {
  const { logout } = useAuth();
  const [loggingOut, setLoggingOut] = useState(false);

  return (
    <Button
      variant="outline"
      size="sm"
      onClick={async () => {
        setLoggingOut(true);
        await logout();
      }}
      disabled={loggingOut}
      className={cn(
        inverted &&
          'border-primary-foreground/25 bg-transparent text-primary-foreground hover:border-primary-foreground/50 hover:bg-primary-hover focus-visible:ring-highlight/60',
        className,
      )}
    >
      {loggingOut ? (
        <Loader2 className="animate-spin" aria-hidden="true" />
      ) : (
        <LogOut aria-hidden="true" />
      )}
      Đăng xuất
    </Button>
  );
}
