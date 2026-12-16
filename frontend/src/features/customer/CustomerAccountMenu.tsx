import { ChevronDown, LogOut } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { Button } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import type { AuthUser } from '@/features/auth/types/auth';
import { CustomerAvatar } from '@/features/customer/components/CustomerAvatar';
import { ACCOUNT_MENU } from '@/features/customer/customer-routes';

export function CustomerAccountMenu({ user }: { user: AuthUser }) {
  const { logout } = useAuth();
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [loggingOut, setLoggingOut] = useState(false);
  const root = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const name = user.fullName.trim();
  useEffect(() => {
    if (!open) return;
    const dismiss = (event: PointerEvent) => {
      if (event.target instanceof Node && !root.current?.contains(event.target)) setOpen(false);
    };
    document.addEventListener('pointerdown', dismiss);
    return () => document.removeEventListener('pointerdown', dismiss);
  }, [open]);

  async function handleLogout() {
    setLoggingOut(true);
    await logout();
    void navigate('/', { replace: true });
  }

  return (
    <div
      ref={root}
      className="relative"
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget)) setOpen(false);
      }}
      onKeyDown={(event) => {
        if (event.key === 'Escape' && open) {
          event.stopPropagation();
          setOpen(false);
          trigger.current?.focus();
        }
      }}
    >
      <Button
        ref={trigger}
        variant="outline"
        className="size-10 gap-1.5 px-0 lg:w-auto lg:px-1.5 lg:pr-3"
        aria-label={name ? `Tài khoản của ${name}` : 'Tài khoản'}
        aria-expanded={open}
        aria-controls="customer-account-menu"
        onClick={() => setOpen(!open)}
      >
        <CustomerAvatar
          key={user.avatarUrl}
          url={user.avatarUrl}
          name={name}
          decorative
          className="size-8 text-xs"
        />
        <span className="hidden max-w-28 truncate lg:inline">{name || 'Tài khoản'}</span>
        <ChevronDown className="hidden lg:block" aria-hidden="true" />
      </Button>
      <div
        id="customer-account-menu"
        hidden={!open}
        className="absolute right-0 z-10 mt-2 w-60 rounded-2xl border bg-card p-2"
      >
        <p className="truncate px-3 py-2 text-sm font-semibold" title={name}>
          {name || 'Tài khoản'}
        </p>
        <ul className="border-y py-1">
          {ACCOUNT_MENU.map(({ to, label }) => (
            <li key={to}>
              <Link
                to={to}
                onClick={() => setOpen(false)}
                className="flex min-h-10 items-center rounded-lg px-3 text-sm font-semibold hover:bg-accent"
              >
                {label}
              </Link>
            </li>
          ))}
        </ul>
        <Button
          variant="ghost"
          className="mt-1 w-full justify-start rounded-lg px-3"
          onClick={() => void handleLogout()}
          disabled={loggingOut}
        >
          <LogOut aria-hidden="true" />
          {loggingOut ? 'Đang đăng xuất…' : 'Đăng xuất'}
        </Button>
      </div>
    </div>
  );
}
