import { BriefcaseBusiness, FileCheck2, IdCard, MailCheck, Wrench } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { IconTile } from '@/components/IconTile';
import { cn } from '@/lib/utils';

const steps = [
  {
    icon: MailCheck,
    title: 'Đăng ký tài khoản',
    description: 'Điền thông tin liên hệ, đặt mật khẩu và nhập mã xác thực gửi đến email của bạn.',
  },
  {
    icon: Wrench,
    title: 'Giới thiệu tay nghề',
    description: 'Chọn dịch vụ, giới thiệu kinh nghiệm và cho biết khu vực bạn có thể nhận việc.',
  },
  {
    icon: IdCard,
    title: 'Xác minh danh tính',
    description:
      'Điền ngày sinh, địa chỉ và tải lên ảnh đại diện cùng ảnh hai mặt CCCD. Chụp khuôn mặt bằng camera nếu được yêu cầu.',
  },
  {
    icon: FileCheck2,
    title: 'Gửi hồ sơ',
    description: 'Kiểm tra thông tin và gửi hồ sơ. Đăng nhập để theo dõi kết quả xét duyệt.',
  },
  {
    icon: BriefcaseBusiness,
    title: 'Bắt đầu nhận việc',
    description: 'Sau khi được duyệt, bạn có thể tìm việc phù hợp và gửi báo giá cho khách hàng.',
  },
];

export function HomierRegistrationSteps() {
  const [revealed, setRevealed] = useState(() => typeof IntersectionObserver === 'undefined');
  const timeline = useRef<HTMLOListElement>(null);

  useEffect(() => {
    const list = timeline.current;
    if (!list || revealed) return;

    const observer = new IntersectionObserver(
      ([entry]) => {
        if (!entry.isIntersecting || entry.intersectionRatio < 0.3) return;
        setRevealed(true);
      },
      { threshold: 0.3 },
    );
    observer.observe(list);
    return () => observer.disconnect();
  }, [revealed]);

  return (
    <section
      aria-labelledby="homier-registration"
      className="mx-auto max-w-7xl px-4 pt-16 sm:px-8 lg:px-10 lg:pt-24"
    >
      <h2
        id="homier-registration"
        className="text-center text-3xl font-extrabold sm:text-4xl lg:text-5xl"
      >
        Quy trình đăng ký trở thành <span className="text-success">Homier</span>
      </h2>
      <ol
        ref={timeline}
        className={cn(
          'relative mt-10 grid gap-8 lg:mt-16 lg:grid-cols-5 lg:gap-5',
          'before:absolute before:inset-y-0 before:left-7 before:w-0.5 before:origin-top before:bg-success',
          'lg:before:inset-x-0 lg:before:top-12 lg:before:h-1 lg:before:w-auto lg:before:origin-left',
          'motion-safe:before:transition-transform motion-safe:before:duration-[1400ms] motion-safe:before:ease-in-out',
          !revealed && 'motion-safe:max-lg:before:scale-y-0 motion-safe:lg:before:scale-x-0',
        )}
      >
        {steps.map(({ icon, title, description }) => (
          <li
            key={title}
            className="relative flex items-start gap-4 lg:flex-col lg:items-center lg:text-center"
          >
            <IconTile
              icon={icon}
              size="lg"
              className="size-14 rounded-full bg-success text-success-foreground lg:size-24 lg:[&>svg]:size-7"
            />
            <div>
              <h3 className="text-lg font-bold">{title}</h3>
              <p className="mt-2 text-sm leading-relaxed text-muted-foreground">{description}</p>
            </div>
          </li>
        ))}
      </ol>
    </section>
  );
}
