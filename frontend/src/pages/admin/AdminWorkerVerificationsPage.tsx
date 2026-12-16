import { PageHeader } from '@/components/PageHeader';
import { AdminVerificationList } from '@/features/worker-verification/components/admin/AdminVerificationList';

export function AdminWorkerVerificationsPage() {
  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Quản trị"
        title="Duyệt hồ sơ thợ"
        description="Kiểm tra thông tin và giấy tờ của thợ trước khi cho phép cung cấp dịch vụ."
      />
      <AdminVerificationList />
    </div>
  );
}
