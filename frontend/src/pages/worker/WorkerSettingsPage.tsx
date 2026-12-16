import { PageHeader } from '@/components/PageHeader';
import { ChangePasswordCard } from '@/features/auth/components/ChangePasswordCard';
import { workerProfileApi } from '@/features/worker-profile/api/worker-profile-api';

export function WorkerSettingsPage() {
  return (
    <section className="grid gap-6">
      <PageHeader title="Cài đặt" />
      <ChangePasswordCard changePassword={workerProfileApi.changePassword} />
    </section>
  );
}
