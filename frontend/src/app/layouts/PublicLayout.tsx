import { useEffect, type ReactNode } from 'react';
import { Outlet, useLocation, useMatch } from 'react-router';
import { AppShell } from '@/features/auth/components/AppShell';
import { LandingFooter } from '@/features/landing/components/LandingClose';
import { LandingHeader } from '@/features/landing/components/LandingHeader';

export function PublicLayout({ children }: { children?: ReactNode }) {
  const home = useMatch('/');
  const services = useMatch('/services');
  const howItWorks = useMatch('/how-it-works');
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
        className: home
          ? 'bg-linear-to-b from-public-intro from-[5rem] to-card to-80% [&>header]:[--background:var(--public-intro)]'
          : services || howItWorks
            ? 'bg-linear-to-b from-worker-intro from-[5rem] to-card to-60% [&>header]:[--background:var(--worker-intro)]'
            : undefined,
        header: <LandingHeader key={key} />,
        footer: <LandingFooter />,
      }}
    >
      {children ?? <Outlet />}
    </AppShell>
  );
}
