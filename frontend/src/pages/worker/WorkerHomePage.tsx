import { RoleHomePlaceholder } from '@/features/auth/components/RoleHomePlaceholder';
import { WorkerProfileCard } from '@/features/worker-verification/components/WorkerProfileCard';

export function WorkerHomePage() {
  return (
    <RoleHomePlaceholder description="Đây là khu vực dành cho thợ sửa chữa.">
      <WorkerProfileCard />
    </RoleHomePlaceholder>
  );
}
