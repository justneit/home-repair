import { MatchingOrigin } from '@/features/matching/MatchingOrigin';
import { useQuery } from '@tanstack/react-query';
import { ExternalLink, LockKeyhole } from 'lucide-react';
import { useEffect } from 'react';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { buttonVariants } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { authStore } from '@/features/auth/session/auth-store';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { profileKeys, workerProfileApi } from '@/features/worker-profile/api/worker-profile-api';
import { PortfolioCard } from '@/features/worker-profile/components/PortfolioCard';
import {
  AvailabilityCard,
  PersonalDetails,
  ProfessionalDetails,
  VerificationDetails,
} from '@/features/worker-profile/components/ProfileDetails';
import { ServiceAreasCard } from '@/features/worker-profile/components/ServiceAreasCard';

export function WorkerProfilePage() {
  const { user } = useAuth();
  const query = useQuery({
    queryKey: profileKeys.mine,
    queryFn: workerProfileApi.mine,
    refetchInterval: ({ state }) =>
      state.data?.latestApplicationStatus === 'PENDING' ? 30_000 : false,
  });
  const profile = query.data;
  const status = profile?.verificationStatus;

  useEffect(() => {
    if (user && status && user.workerVerificationStatus !== status) {
      authStore.updateUser({ ...user, workerVerificationStatus: status });
    }
  }, [user, status]);

  return (
    <div className="grid gap-6">
      <PageHeader
        title="Hồ sơ của tôi"
        description="Quản lý thông tin chuyên môn, khu vực phục vụ và trạng thái nhận việc."
        actions={
          status === 'APPROVED' &&
          profile && (
            <Link to={`/workers/${profile.id}`} className={buttonVariants({ variant: 'outline' })}>
              <ExternalLink aria-hidden="true" />
              Xem hồ sơ công khai
            </Link>
          )
        }
      />
      {query.isPending && <AccountLoading>Đang tải hồ sơ…</AccountLoading>}
      {query.isError && <AccountFeedback error={query.error} retry={() => query.refetch()} />}
      {profile && (
        <>
          <div className="grid items-start gap-6 lg:grid-cols-2">
            <PersonalDetails profile={profile} />
            <div className="grid gap-6">
              <VerificationDetails profile={profile} />
              <AvailabilityCard profile={profile} />
            </div>
          </div>
          <div className="grid items-start gap-6 lg:grid-cols-2">
            <ProfessionalDetails profile={profile} />
            <ServiceAreasCard areas={profile.serviceAreas} />
          </div>
          {status === 'APPROVED' && <MatchingOrigin />}
          <PortfolioCard items={profile.portfolio} />
        </>
      )}
      <Link
        to="/worker/settings"
        className={buttonVariants({ variant: 'outline', className: 'justify-self-start' })}
      >
        <LockKeyhole aria-hidden="true" />
        Đổi mật khẩu
      </Link>
    </div>
  );
}
