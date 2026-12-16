import { PageHeader } from '@/components/PageHeader';
import { ChangePasswordCard } from '@/features/auth/components/ChangePasswordCard';
import { customerApi } from '@/features/customer/api/customer-api';
import { CUSTOMER_PAGES } from '@/features/customer/customer-routes';

export function CustomerSettingsPage() {
  return (
    <section className="grid min-w-0 gap-6">
      <PageHeader title={CUSTOMER_PAGES.settings.label} />
      <ChangePasswordCard changePassword={customerApi.changePassword} />
    </section>
  );
}
