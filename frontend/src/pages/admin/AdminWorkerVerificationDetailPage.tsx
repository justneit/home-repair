import { useParams } from 'react-router';
import { AdminVerificationDetail } from '@/features/worker-verification/components/admin/AdminVerificationDetail';
import { NotFoundPage } from '@/pages/errors/NotFoundPage';

export function AdminWorkerVerificationDetailPage() {
  const applicationId = Number(useParams().applicationId);
  if (!Number.isInteger(applicationId) || applicationId <= 0) {
    return <NotFoundPage embedded />;
  }
  return <AdminVerificationDetail key={applicationId} applicationId={applicationId} />;
}
