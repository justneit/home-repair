import { BadgeCheck, CalendarClock, FileText, MapPin, ReceiptText } from 'lucide-react';
import { IconTile } from '@/components/IconTile';
import { Alert } from '@/components/ui/alert';
import { Card } from '@/components/ui/card';

const benefits = [
  {
    icon: MapPin,
    title: 'Tìm việc đúng nghề',
    description: 'Xem yêu cầu sửa chữa phù hợp với chuyên môn và khu vực bạn đã đăng ký.',
  },
  {
    icon: CalendarClock,
    title: 'Linh hoạt thời gian',
    description: 'Chọn việc phù hợp với lịch của bạn. Khi bận, bạn có thể tạm ngừng nhận việc mới.',
  },
  {
    icon: ReceiptText,
    title: 'Chủ động báo giá',
    description:
      'Xem mô tả và ảnh hiện trạng để ước tính chi phí, rồi gửi báo giá trực tiếp cho khách hàng.',
  },
  {
    icon: BadgeCheck,
    title: 'Xây dựng uy tín',
    description:
      'Chia sẻ ảnh công trình đã làm và nhận đánh giá từ khách hàng sau mỗi lần sửa chữa.',
  },
];

export function HomierBenefits() {
  return (
    <section
      aria-labelledby="homier-benefits"
      className="mx-auto max-w-7xl px-4 pt-16 sm:px-8 lg:px-10 lg:pt-24"
    >
      <h2
        id="homier-benefits"
        className="text-center text-3xl font-extrabold sm:text-4xl lg:text-5xl"
      >
        Đặc quyền của <span className="text-success">Homier</span>
      </h2>
      <ul className="mt-8 grid gap-5 sm:grid-cols-2 lg:mt-12 lg:grid-cols-4">
        {benefits.map(({ icon, title, description }) => (
          <li key={title}>
            <Card className="h-full gap-3 p-6 shadow-md shadow-primary/10 transition-[translate,box-shadow] duration-200 ease-out hover:shadow-xl hover:shadow-primary/15 motion-safe:hover:-translate-y-1 motion-reduce:transition-none lg:py-8">
              <IconTile
                icon={icon}
                size="lg"
                className="mb-2 bg-success text-success-foreground sm:size-14"
              />
              <h3 className="text-xl font-bold">{title}</h3>
              <p className="text-sm leading-relaxed text-muted-foreground">{description}</p>
            </Card>
          </li>
        ))}
      </ul>
      <Alert
        variant="success"
        className="mt-8 border-transparent bg-worker-intro p-5 text-foreground lg:mt-14"
      >
        <FileText aria-hidden="true" className="text-success" />
        <div className="grid gap-1">
          <h3 className="text-base font-bold">Homier là ai?</h3>
          <p className="leading-relaxed sm:text-base">
            Homier là tên gọi của thợ sửa chữa trên Homivo. Sau khi hồ sơ được duyệt, bạn có thể gửi
            báo giá cho khách hàng trong khu vực. Khi khách chọn báo giá của bạn, hai bên có thể
            trao đổi qua Homivo để thống nhất chi tiết công việc.
          </p>
        </div>
      </Alert>
    </section>
  );
}
