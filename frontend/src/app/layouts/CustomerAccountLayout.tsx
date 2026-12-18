import { NavLink, Outlet } from 'react-router';
import { PublicLayout } from '@/app/layouts/PublicLayout';
import { buttonVariants } from '@/components/ui/button';
import { CUSTOMER_PAGES } from '@/features/customer/customer-routes';

const accountNavigation = [
  CUSTOMER_PAGES.profile,
  CUSTOMER_PAGES.addresses,
  CUSTOMER_PAGES.payments,
  CUSTOMER_PAGES.reviews,
  CUSTOMER_PAGES.settings,
];

export function CustomerAccountLayout() {
  return (
    <PublicLayout>
      <div className="mx-auto grid max-w-6xl items-start gap-6 px-4 py-8 sm:px-6 sm:py-12 lg:grid-cols-[14rem_minmax(0,1fr)] lg:gap-10">
        <nav aria-label="Điều hướng tài khoản" className="rounded-2xl border bg-card p-2">
          <ul className="flex flex-wrap gap-1 lg:flex-col">
            {accountNavigation.map(({ to, label }) => (
              <li key={to}>
                <NavLink
                  to={to}
                  className={buttonVariants({
                    variant: 'ghost',
                    className:
                      'aria-[current=page]:bg-highlight aria-[current=page]:text-highlight-foreground lg:w-full lg:justify-start',
                  })}
                >
                  {label}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
        <Outlet />
      </div>
    </PublicLayout>
  );
}
