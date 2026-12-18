import { PageHeader } from '@/components/PageHeader';
import { Reviews } from '@/features/reviews/Reviews';

const titles = {
  customer: 'Đánh giá của tôi',
  worker: 'Đánh giá từ khách hàng',
  admin: 'Kiểm duyệt đánh giá',
};
export function ReviewsPage({ scope }: { scope: keyof typeof titles }) {
  return (
    <div className="grid min-w-0 gap-6">
      <PageHeader
        title={titles[scope]}
        description={
          scope === 'admin'
            ? 'Chỉ ẩn nội dung vi phạm và ghi rõ lý do. Điểm thấp hoặc ý kiến tiêu cực không phải là vi phạm.'
            : scope === 'worker'
              ? 'Theo dõi trải nghiệm của khách hàng và phản hồi công khai.'
              : 'Xem lại các dịch vụ bạn đã đánh giá và phản hồi của thợ.'
        }
      />
      <Reviews scope={scope} />
    </div>
  );
}
