import { ChatIcon } from '@/features/chat/ChatLinks';
import { NotificationBell } from '@/features/notifications/Notifications';
import { Menu, X } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { Link, NavLink } from 'react-router';
import { BrandLogo } from '@/components/BrandLogo';
import { Button, buttonVariants } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { CustomerAccountMenu } from '@/features/customer/CustomerAccountMenu';
import { CUSTOMER_PAGES } from '@/features/customer/customer-routes';
import { accountLink, landingNav } from '@/features/landing/landing-links';
import { cn } from '@/lib/utils';

const guestLink = cn(buttonVariants({ variant: 'ghost' }), 'px-3');

const customerNav = [
  landingNav[0],
  landingNav[1],
  { to: CUSTOMER_PAGES.requests.to, label: 'Yêu cầu của tôi' },
];

export function LandingHeader() {
  const { user, status } = useAuth();
  const customer = user?.role === 'CUSTOMER' ? user : null;
  const [scrolled, setScrolled] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);
  const menuButton = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    function updateHeader() {
      setScrolled(window.scrollY > 8);
    }

    updateHeader();
    window.addEventListener('scroll', updateHeader, { passive: true });
    return () => window.removeEventListener('scroll', updateHeader);
  }, []);

  const authLinks =
    status === 'initializing' ? (
      <span className="sr-only" role="status">
        Đang kiểm tra phiên đăng nhập
      </span>
    ) : user ? (
      <Link to={accountLink(user)} className={buttonVariants()}>
        Vào tài khoản
      </Link>
    ) : (
      <>
        <Link to="/register" className={guestLink}>
          Đăng ký
        </Link>
        <Link to="/login" className={guestLink}>
          Đăng nhập
        </Link>
        <Link
          to="/become-worker"
          className={cn(buttonVariants({ variant: 'secondary' }), 'text-success')}
        >
          Trở thành thợ
        </Link>
      </>
    );
  const links = customer ? customerNav : landingNav;

  return (
    <header
      className={cn(
        'sticky top-0 z-30 border-b bg-background transition-[background-color,border-color] motion-reduce:transition-none',
        scrolled ? 'border-border bg-card' : 'border-transparent',
      )}
      onKeyDown={(event) => {
        if (event.key === 'Escape' && menuOpen) {
          setMenuOpen(false);
          menuButton.current?.focus();
        }
      }}
    >
      <div className="mx-auto flex h-18 max-w-7xl items-center justify-between gap-2 px-5 sm:px-8 lg:grid lg:h-20 lg:grid-cols-[1fr_auto_1fr] lg:gap-4 lg:px-10">
        <BrandLogo compactOnMobile />
        <nav aria-label="Điều hướng chính" className="hidden lg:block">
          <NavLinks links={links} />
        </nav>
        <div className="flex items-center justify-end gap-1">
          {customer ? (
            <>
              <ChatIcon />
              <NotificationBell />
              <CustomerAccountMenu user={customer} />
            </>
          ) : (
            <div className="hidden items-center gap-1 lg:flex">{authLinks}</div>
          )}
          <Button
            ref={menuButton}
            variant="outline"
            size="icon"
            className="lg:hidden"
            aria-label={menuOpen ? 'Đóng điều hướng' : 'Mở điều hướng'}
            aria-expanded={menuOpen}
            aria-controls="landing-mobile-nav"
            onClick={() => setMenuOpen(!menuOpen)}
          >
            {menuOpen ? <X aria-hidden="true" /> : <Menu aria-hidden="true" />}
          </Button>
        </div>
      </div>
      <nav
        id="landing-mobile-nav"
        aria-label="Điều hướng di động"
        hidden={!menuOpen}
        className="absolute inset-x-0 top-full border-y bg-card px-5 py-4 sm:px-8 lg:hidden"
      >
        <NavLinks links={links} onNavigate={() => setMenuOpen(false)} />
        {!customer && status !== 'initializing' && (
          <div className="mt-3 flex flex-wrap gap-2 border-t pt-4">{authLinks}</div>
        )}
      </nav>
    </header>
  );
}

const activeLink = 'aria-[current=page]:bg-highlight aria-[current=page]:text-highlight-foreground';

function NavLinks({
  links,
  onNavigate,
}: {
  links: { to: string; label: string }[];
  onNavigate?: () => void;
}) {
  return (
    <ul className="flex flex-col lg:flex-row lg:gap-2">
      {links.map(({ to, label }) => (
        <li key={to}>
          {to.includes('#') ? (
            <Link to={to} onClick={onNavigate} className={buttonVariants({ variant: 'ghost' })}>
              {label}
            </Link>
          ) : (
            <NavLink
              to={to}
              onClick={onNavigate}
              className={buttonVariants({ variant: 'ghost', className: activeLink })}
            >
              {label}
            </NavLink>
          )}
        </li>
      ))}
    </ul>
  );
}
