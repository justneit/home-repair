import {
  BadgeCheck,
  CalendarDays,
  ClipboardPenLine,
  MapPin,
  MessageSquareText,
  ReceiptText,
  Wrench,
  type LucideIcon,
} from 'lucide-react';
import { IconTile } from '@/components/IconTile';
import { Badge } from '@/components/ui/badge';
import { cn } from '@/lib/utils';

const steps = [
  {
    title: 'Đăng yêu cầu',
    description: 'Mô tả việc cần sửa, chọn danh mục và cho biết khu vực của bạn.',
    icon: ClipboardPenLine,
  },
  {
    title: 'Nhận báo giá',
    description: 'Xem báo giá từ thợ và trao đổi về phạm vi công việc trước khi quyết định.',
    icon: ReceiptText,
  },
  {
    title: 'Hoàn tất sửa chữa',
    description: 'Thống nhất lịch hẹn với thợ và kiểm tra kết quả sau khi công việc hoàn thành.',
    icon: Wrench,
  },
];

export function HowItWorks() {
  return (
    <section id="cach-hoat-dong" aria-labelledby="process-title" className="scroll-mt-20">
      <div
        data-reveal
        className="mx-auto grid max-w-7xl gap-9 px-5 py-15 sm:px-8 sm:py-21 lg:grid-cols-[0.8fr_1.2fr] lg:gap-20 lg:px-10"
      >
        <div>
          <Badge variant="outline" className="mb-4 bg-card">
            Sắp ra mắt
          </Badge>
          <h2
            id="process-title"
            className="max-w-[12ch] text-4xl leading-[1.12] font-bold text-primary sm:text-5xl"
          >
            Từ việc cần sửa đến lúc xong việc.
          </h2>
          <p className="mt-4 max-w-sm leading-relaxed text-muted-foreground">
            Đây là quy trình Homivo đang xây dựng để bạn dễ theo dõi từng bước sửa chữa.
          </p>
        </div>
        <ol className="divide-y border-y">
          {steps.map(({ title, description, icon }, index) => (
            <li
              key={title}
              className="grid grid-cols-[auto_1fr] items-start gap-3 py-5 sm:grid-cols-[auto_auto_1fr] sm:gap-5 sm:py-6"
            >
              <span
                aria-hidden="true"
                className="mt-1 min-w-8 text-lg font-semibold text-primary sm:text-xl"
              >
                {String(index + 1).padStart(2, '0')}
              </span>
              <IconTile icon={icon} className="hidden sm:grid" />
              <div>
                <h3 className="text-xl font-bold text-primary">{title}</h3>
                <p className="mt-1.5 max-w-md leading-relaxed text-muted-foreground">
                  {description}
                </p>
              </div>
            </li>
          ))}
        </ol>
      </div>
    </section>
  );
}

const upcomingBenefits = [
  {
    title: 'Báo giá minh bạch',
    description: 'Xem chi phí dự kiến trước khi đồng ý sửa chữa.',
    icon: ReceiptText,
    className: 'bg-card',
  },
  {
    title: 'Tìm thợ theo khu vực',
    description: 'Tìm theo khu vực phục vụ và loại công việc.',
    icon: MapPin,
    className: 'bg-secondary',
  },
  {
    title: 'Đánh giá của khách hàng',
    available: true,
    description: 'Tham khảo trải nghiệm của khách sau khi sửa chữa.',
    icon: MessageSquareText,
    className: 'bg-secondary',
  },
  {
    title: 'Hẹn lịch linh hoạt',
    description: 'Trao đổi với thợ để chọn thời gian phù hợp.',
    icon: CalendarDays,
    className: 'bg-card',
  },
];

export function WhyHomivo() {
  return (
    <section id="ve-homivo" aria-labelledby="benefits-title" className="scroll-mt-20 border-t">
      <div data-reveal className="mx-auto max-w-7xl px-5 py-15 sm:px-8 sm:py-21 lg:px-10">
        <div className="mb-8 grid gap-3 md:grid-cols-[1fr_minmax(16rem,25rem)] md:items-end">
          <h2 id="benefits-title" className="text-4xl font-bold text-primary sm:text-5xl">
            Vì sao chọn Homivo?
          </h2>
          <p className="max-w-lg leading-relaxed text-muted-foreground md:justify-self-end">
            Homivo bắt đầu từ việc xác minh hồ sơ thợ và đang phát triển các công cụ để bạn chủ động
            hơn khi sửa nhà.
          </p>
        </div>

        <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-[1.35fr_1fr_1fr]">
          <li className="flex flex-col overflow-hidden rounded-3xl bg-primary text-primary-foreground sm:col-span-2 lg:col-span-1 lg:row-span-2">
            <div className="p-6 sm:p-7">
              <IconTile icon={BadgeCheck} size="lg" className="mb-5" />
              <h3 className="text-2xl font-bold">Hồ sơ thợ được xét duyệt</h3>
              <p className="mt-2 max-w-md leading-relaxed">
                Quản trị viên xem xét giấy tờ tùy thân và hồ sơ nghề nghiệp trước khi thợ được sử
                dụng các tính năng cung cấp dịch vụ.
              </p>
            </div>
            <img
              src="/images/homivo-detail.webp"
              alt="Tay người thợ đo cạnh tủ gỗ bằng thước dây"
              width={800}
              height={450}
              loading="lazy"
              decoding="async"
              className="aspect-[2/1] min-h-36 w-full flex-1 object-cover"
            />
          </li>
          {upcomingBenefits.map((benefit) => (
            <Benefit key={benefit.title} {...benefit} />
          ))}
        </ul>
      </div>
    </section>
  );
}

function Benefit({
  available,
  title,
  description,
  icon,
  className,
}: {
  available?: boolean;
  title: string;
  description: string;
  icon: LucideIcon;
  className: string;
}) {
  return (
    <li className={cn('grid content-between gap-5 rounded-3xl border p-5 sm:p-6', className)}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <IconTile icon={icon} className="bg-card" />
        <Badge variant="outline" className="bg-card">
          {available ? 'Đã có' : 'Sắp ra mắt'}
        </Badge>
      </div>
      <div>
        <h3 className="text-lg font-bold text-primary">{title}</h3>
        <p className="mt-1.5 leading-relaxed text-foreground">{description}</p>
      </div>
    </li>
  );
}
