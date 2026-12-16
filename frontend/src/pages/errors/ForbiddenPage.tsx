import { ShieldX } from 'lucide-react';
import { ErrorPage } from '@/pages/errors/ErrorPage';

export function ForbiddenPage() {
  return (
    <ErrorPage
      code="403"
      icon={ShieldX}
      title="Bạn không có quyền truy cập trang này"
      description="Trang này dành cho loại tài khoản khác. Vui lòng quay lại trang chủ."
    />
  );
}
