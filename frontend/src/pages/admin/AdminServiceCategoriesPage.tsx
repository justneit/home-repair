import { PageHeader } from '@/components/PageHeader';
import { AdminServiceCategoriesManager } from '@/features/service-categories/components/AdminServiceCategoriesManager';

export function AdminServiceCategoriesPage() {
  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Quản trị"
        title="Danh mục dịch vụ"
        description="Danh mục đang hoạt động được hiển thị cho thợ khi đăng ký."
      />
      <AdminServiceCategoriesManager />
    </div>
  );
}
