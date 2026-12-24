import { CalendarCheck, MapPin, Star, Wrench } from 'lucide-react';
import { Link } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { ServicePhoto } from '@/features/service-categories/components/ServicePhoto';
import { BrandLogo } from '@/components/BrandLogo';
import { buttonVariants } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { accountLink, landingNav, newRequestLink } from '@/features/landing/landing-links';
import { cn } from '@/lib/utils';

const workerBenefits = [
  {
    icon: Wrench,
    title: 'Giới thiệu tay nghề',
    description:
      'Chia sẻ kinh nghiệm và hình ảnh những công việc bạn đã hoàn thành để khách hàng hiểu rõ chuyên môn của bạn.',
  },
  {
    icon: MapPin,
    title: 'Tìm việc gần bạn',
    description:
      'Chọn khu vực phục vụ để xem những yêu cầu sửa chữa phù hợp với tay nghề của mình.',
  },
  {
    icon: CalendarCheck,
    title: 'Chủ động báo giá và hẹn lịch',
    description:
      'Trao đổi với khách, đề xuất chi phí và chọn thời gian làm việc phù hợp với cả hai bên.',
  },
  {
    icon: Star,
    title: 'Xây dựng uy tín qua từng lần sửa',
    description: 'Đánh giá từ những khách hàng trước giúp người tiếp theo tự tin hơn khi chọn bạn.',
  },
];

const photoColumns = [
  ['Điện dân dụng', 'Sửa khóa', 'Sơn nhà'],
  ['Mộc', 'Sửa máy lạnh', 'Sửa đường nước', 'Lắp đặt'],
  ['Máy giặt', 'Lắp đặt', 'Mộc'],
];

function WorkerCollage() {
  return (
    <div
      aria-hidden="true"
      className="relative h-72 overflow-hidden mask-y-from-75% sm:h-96 lg:h-auto"
    >
      <div className="absolute inset-0 grid grid-cols-3 gap-2 sm:gap-4">
        {photoColumns.map((column, index) => (
          <div
            key={index}
            className={cn(
              'worker-photo-column relative',
              index === 1 ? '-top-[22%] h-[148%]' : '-top-[5%] h-[111%]',
            )}
          >
            {[0, 1].map((copy) => (
              <div key={copy} className="grid h-full auto-rows-fr gap-2 pb-2 sm:gap-4 sm:pb-4">
                {column.map((name) => (
                  <div key={name} className="relative overflow-hidden rounded-lg bg-secondary">
                    <ServicePhoto name={name} />
                  </div>
                ))}
              </div>
            ))}
          </div>
        ))}
      </div>
    </div>
  );
}

export function WorkerRecruitment() {
  const { user, status } = useAuth();
  const isWorker = user?.role === 'WORKER';

  return (
    <section id="danh-cho-tho" aria-labelledby="worker-title" className="scroll-mt-20">
      <div className="mx-auto grid max-w-7xl gap-8 px-5 py-12 sm:px-8 sm:py-16 lg:grid-cols-2 lg:gap-16 lg:px-10">
        <div className="lg:py-6">
          <h2
            id="worker-title"
            className="text-3xl leading-tight font-bold text-primary sm:text-4xl lg:text-[2.625rem]"
          >
            Cùng Homivo đưa tay nghề của bạn đến nhiều gia đình
          </h2>
          <ul className="mt-8 grid gap-6">
            {workerBenefits.map(({ icon, title, description }) => (
              <li key={title} className="flex items-start gap-4">
                <IconTile icon={icon} tone="primary" className="rounded-full" />
                <div>
                  <h3 className="text-lg font-bold text-primary">{title}</h3>
                  <p className="mt-1 leading-relaxed text-muted-foreground">{description}</p>
                </div>
              </li>
            ))}
          </ul>
          {user && !isWorker ? (
            <p className="mt-7 border-t pt-5 text-sm leading-relaxed text-muted-foreground">
              Muốn đăng ký làm thợ? Hãy đăng xuất và tạo tài khoản riêng dành cho thợ.
            </p>
          ) : (
            <Link
              to={isWorker ? '/worker/verification' : '/register?role=worker'}
              className={buttonVariants({
                variant: 'highlight',
                size: 'lg',
                className: cn('mt-7', status === 'initializing' && 'invisible'),
              })}
            >
              {isWorker ? 'Hồ sơ xác minh của tôi' : 'Đăng ký làm thợ'}
            </Link>
          )}
        </div>
        <WorkerCollage />
      </div>
    </section>
  );
}

export function LandingFinalCta() {
  const { user } = useAuth();

  return (
    <section aria-labelledby="final-title" className="bg-highlight text-highlight-foreground">
      <div
        data-reveal
        className="mx-auto flex max-w-7xl flex-col items-start justify-between gap-6 px-5 py-11 sm:px-8 sm:py-14 md:flex-row md:items-center lg:px-10"
      >
        <div>
          <h2 id="final-title" className="text-4xl leading-tight font-bold sm:text-5xl">
            Nhà an tâm, sống tiện nghi.
          </h2>
          <p className="mt-3 leading-relaxed">
            Mô tả việc cần sửa và gửi yêu cầu miễn phí trên Homivo.
          </p>
        </div>
        <Link
          to={newRequestLink(user)}
          className={buttonVariants({ size: 'lg', className: 'focus-visible:ring-primary' })}
        >
          {user && user.role !== 'CUSTOMER' ? 'Vào tài khoản' : 'Gửi yêu cầu sửa chữa'}
        </Link>
      </div>
    </section>
  );
}

export function LandingFooter() {
  const { user, status } = useAuth();

  return (
    <footer className="bg-card">
      <div className="mx-auto max-w-7xl px-5 pt-10 sm:px-8 lg:px-10">
        <div className="grid gap-8 pb-8 sm:grid-cols-2 lg:grid-cols-[1.6fr_1fr_1fr]">
          <div>
            <BrandLogo />
            <p className="mt-2 max-w-xs text-sm leading-relaxed text-muted-foreground">
              Homivo là nền tảng kết nối khách hàng và thợ sửa chữa nhà cửa.
            </p>
          </div>
          <div>
            <h2 className="mb-1 text-sm font-bold text-primary">Khám phá</h2>
            <ul>
              {landingNav.map(({ to, label }) => (
                <li key={to}>
                  <Link to={to} className={footerLink}>
                    {label}
                  </Link>
                </li>
              ))}
            </ul>
          </div>
          <div>
            <h2 className="mb-1 text-sm font-bold text-primary">Tham gia Homivo</h2>
            <ul>
              <li>
                <Link
                  to={accountLink(user)}
                  className={cn(footerLink, status === 'initializing' && 'invisible')}
                >
                  {user ? 'Tài khoản của tôi' : 'Dành cho khách hàng'}
                </Link>
              </li>
              <li>
                <Link to="/#danh-cho-tho" className={footerLink}>
                  Dành cho thợ sửa chữa
                </Link>
              </li>
            </ul>
          </div>
        </div>
        <p className="border-t py-5 text-sm text-muted-foreground">
          © {new Date().getFullYear()} Homivo.
        </p>
      </div>
    </footer>
  );
}

const footerLink =
  'inline-flex min-h-10 items-center rounded-sm text-sm text-muted-foreground underline-offset-4 hover:underline';
