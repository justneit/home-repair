import { PageHeader } from '@/components/PageHeader';
import { WorkerVerificationView } from '@/features/worker-verification/components/WorkerVerificationView';

export function WorkerVerificationPage() {
  return (
    <div className="mx-auto grid max-w-4xl gap-6">
      <PageHeader eyebrow="Khu vực thợ" title="Hồ sơ xác minh thợ" />
      <WorkerVerificationView />
    </div>
  );
}
