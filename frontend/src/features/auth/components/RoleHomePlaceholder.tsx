import { useQuery } from '@tanstack/react-query';
import { Mail, Phone } from 'lucide-react';
import type { ReactNode } from 'react';
import { IconTile } from '@/components/IconTile';
import { authApi } from '@/features/auth/api/auth-api';
import { useAuth } from '@/features/auth/hooks/useAuth';

/** Minimal protected page per role until the real dashboards are built. */
export function RoleHomePlaceholder({
  description,
  children,
}: {
  description: string;
  children?: ReactNode;
}) {
  const { user: sessionUser } = useAuth();
  // Loads the account from the protected /auth/me endpoint (exercises bearer auth + refresh).
  const { data: user = sessionUser } = useQuery({ queryKey: ['auth', 'me'], queryFn: authApi.me });

  if (!user) return null;

  // The role itself is shown in the AppShell header.
  const details = [
    { icon: Mail, label: 'Email', value: user.email },
    { icon: Phone, label: 'Số điện thoại', value: user.phoneNumber },
  ];

  return (
    <div className="grid gap-6">
      <section className="grid gap-4 lg:grid-cols-[minmax(0,3fr)_minmax(0,2fr)]">
        <div className="flex min-h-48 flex-col justify-end gap-3 rounded-3xl bg-primary p-6 text-primary-foreground sm:p-8">
          <p className="text-xs font-semibold tracking-[0.14em] text-highlight uppercase">
            Bảng điều khiển
          </p>
          <h1 className="text-3xl font-bold sm:text-4xl">Xin chào, {user.fullName}!</h1>
          <p className="text-primary-foreground/75">{description}</p>
        </div>
        <dl className="grid gap-3 rounded-3xl border bg-card p-4 sm:p-5">
          {details.map(({ icon, label, value }) => (
            <div key={label} className="flex items-center gap-3">
              <IconTile icon={icon} />
              <div className="min-w-0">
                <dt className="text-xs text-muted-foreground">{label}</dt>
                <dd className="font-semibold break-all">{value}</dd>
              </div>
            </div>
          ))}
        </dl>
      </section>
      {children}
    </div>
  );
}
