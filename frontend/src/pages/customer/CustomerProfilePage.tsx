import { useQuery } from '@tanstack/react-query';
import { PageHeader } from '@/components/PageHeader';
import { authApi } from '@/features/auth/api/auth-api';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { CustomerProfileForm } from '@/features/customer/components/CustomerProfileForm';
import { CUSTOMER_PAGES } from '@/features/customer/customer-routes';

export function CustomerProfilePage() {
  const profile = useQuery({ queryKey: ['auth', 'me'], queryFn: authApi.me });
  return (
    <section className="grid min-w-0 gap-6">
      <PageHeader
        title={CUSTOMER_PAGES.profile.label}
        description="Quản lý thông tin liên hệ và ảnh đại diện của bạn trên Homivo."
      />
      {profile.isPending && <AccountLoading>Đang tải hồ sơ…</AccountLoading>}
      {profile.isError && (
        <AccountFeedback error={profile.error} retry={() => void profile.refetch()} />
      )}
      {profile.data && <CustomerProfileForm key={profile.data.id} profile={profile.data} />}
    </section>
  );
}
