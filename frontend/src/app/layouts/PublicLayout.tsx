import { useEffect, type ReactNode } from 'react';
import { Outlet, useLocation } from 'react-router';
import { AppShell } from '@/features/auth/components/AppShell';
import { LandingFooter } from '@/features/landing/components/LandingClose';
import { LandingHeader } from '@/features/landing/components/LandingHeader';

export function PublicLayout({ children }: { children?: ReactNode }) {
  const { hash, key, pathname } = useLocation();

  useEffect(() => {
    const anchor = document.getElementById(hash.slice(1));
    if (anchor) {
      anchor.scrollIntoView?.();
    } else {
      document.documentElement.scrollTop = 0;
    }
  }, [hash, key, pathname]);

  return (
    <AppShell
      marketplace={{
        header: <LandingHeader key={key} />,
        footer: <LandingFooter />,
      }}
    >
      {children ?? <Outlet />}
    </AppShell>
  );
}
