import { SearchX } from 'lucide-react';
import { ErrorPage } from '@/pages/errors/ErrorPage';

export function NotFoundPage({ embedded = false }: { embedded?: boolean }) {
  return (
    <ErrorPage
      embedded={embedded}
      code="404"
      icon={SearchX}
      title="Không tìm thấy trang"
      description="Trang bạn tìm kiếm không tồn tại hoặc đã được di chuyển."
    />
  );
}
