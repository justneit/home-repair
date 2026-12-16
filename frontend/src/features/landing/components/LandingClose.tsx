import { Check, Plus } from 'lucide-react';
import { Link } from 'react-router';
import { BrandLogo } from '@/components/BrandLogo';
import { buttonVariants } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { accountLink, landingNav, newRequestLink } from '@/features/landing/landing-links';
import { cn } from '@/lib/utils';

const questions = [
  {
    title: 'Homivo hoạt động như thế nào?',
    answer:
      'Bạn đăng yêu cầu sửa chữa miễn phí: chọn dịch vụ, mô tả vấn đề, địa chỉ và thời gian mong muốn. Homivo đang phát triển tính năng để thợ gửi báo giá và bạn chọn thợ phù hợp.',
  },
  {
    title: 'Homivo xác minh thợ như thế nào?',
    answer:
      'Thợ cung cấp giấy tờ tùy thân, ảnh chân dung và thông tin nghề nghiệp. Quản trị viên xét duyệt hồ sơ thủ công. Thợ cần được duyệt trước khi sử dụng các tính năng cung cấp dịch vụ.',
  },
  {
    title: 'Chi phí sửa chữa được tính như thế nào?',
    answer:
      'Homivo hiện chưa có bảng giá hoặc tính năng báo giá. Khi tính năng ra mắt, chi phí sẽ do thợ báo theo công việc cụ thể để bạn xem trước khi đồng ý.',
  },
  {
    title: 'Tôi có thể gửi yêu cầu sửa chữa ngay không?',
    answer:
      'Có. Bạn có thể bắt đầu mô tả việc cần sửa ngay, rồi đăng nhập hoặc tạo tài khoản khách hàng để đăng yêu cầu. Đăng yêu cầu hoàn toàn miễn phí và bạn có thể chỉnh sửa hoặc hủy khi yêu cầu còn mở.',
  },
  {
    title: 'Làm sao để trở thành thợ trên Homivo?',
    answer:
      'Chọn Thợ sửa chữa khi đăng ký, xác thực email rồi khai thông tin nghề nghiệp, khu vực phục vụ và tải giấy tờ xác minh. Sau khi gửi hồ sơ, bạn có thể đăng nhập để theo dõi kết quả xét duyệt.',
  },
];

export function WorkerRecruitment() {
  const { user, status } = useAuth();
  const isWorker = user?.role === 'WORKER';

  return (
    <section
      id="danh-cho-tho"
      aria-labelledby="worker-title"
      className="scroll-mt-20 bg-primary text-primary-foreground"
    >
      <div
        data-reveal
        className="mx-auto grid max-w-7xl gap-8 px-5 py-12 sm:px-8 sm:py-16 lg:grid-cols-[1fr_1fr] lg:items-center lg:gap-15 lg:px-10"
      >
        <img
          src="/images/homivo-worker.webp"
          width={960}
          height={720}
          loading="lazy"
          decoding="async"
          alt="Thợ sửa chữa chuẩn bị dụng cụ trong túi đồ nghề tại một căn nhà sáng"
          className="aspect-[4/3] w-full rounded-3xl object-cover sm:aspect-[5/3] lg:aspect-[4/3]"
        />
        <div>
          <p className="mb-4 text-sm font-semibold tracking-[0.13em] uppercase">
            Dành cho thợ sửa chữa
          </p>
          <h2
            id="worker-title"
            className="max-w-[16ch] text-4xl leading-[1.12] font-bold sm:text-5xl"
          >
            Đưa tay nghề của bạn đến nhiều mái nhà.
          </h2>
          <p className="mt-4 max-w-lg leading-relaxed">
            Tạo hồ sơ nghề nghiệp ngay hôm nay để sẵn sàng kết nối với khách hàng khi tính năng tìm
            thợ ra mắt.
          </p>
          <ul className="mt-5 grid gap-3">
            <li className="flex gap-2.5">
              <Check aria-hidden="true" className="mt-0.5 size-5 shrink-0" /> Giới thiệu kinh nghiệm
              và dịch vụ của bạn.
            </li>
            <li className="flex gap-2.5">
              <Check aria-hidden="true" className="mt-0.5 size-5 shrink-0" /> Chọn danh mục chuyên
              môn và khu vực phục vụ.
            </li>
          </ul>
          {user && !isWorker ? (
            <p className="mt-6 max-w-lg rounded-xl border border-primary-foreground/35 p-4 text-sm leading-relaxed">
              Mỗi tài khoản có một vai trò. Để đăng ký làm thợ, hãy đăng xuất và tạo tài khoản thợ
              riêng.
            </p>
          ) : (
            <Link
              to={isWorker ? '/worker/verification' : '/register?role=worker'}
              className={buttonVariants({
                variant: 'highlight',
                size: 'lg',
                className: cn(
                  'mt-7 focus-visible:ring-highlight/60',
                  status === 'initializing' && 'invisible',
                ),
              })}
            >
              {isWorker ? 'Hồ sơ xác minh của tôi' : 'Đăng ký làm thợ'}
            </Link>
          )}
        </div>
      </div>
    </section>
  );
}

export function LandingFaq() {
  return (
    <section id="cau-hoi" aria-labelledby="faq-title" className="scroll-mt-20">
      <div
        data-reveal
        className="mx-auto grid max-w-7xl gap-8 px-5 py-15 sm:px-8 sm:py-21 lg:grid-cols-[0.8fr_1.2fr] lg:gap-20 lg:px-10"
      >
        <h2 id="faq-title" className="max-w-[12ch] text-4xl font-bold text-primary sm:text-5xl">
          Câu hỏi thường gặp
        </h2>
        <div className="divide-y border-y">
          {questions.map(({ title, answer }) => (
            <details key={title} name="landing-faq" className="group">
              <summary className="flex min-h-15 cursor-pointer list-none items-center justify-between gap-4 rounded-sm py-4 text-base font-semibold text-primary [&::-webkit-details-marker]:hidden">
                {title}
                <Plus
                  aria-hidden="true"
                  className="size-5 shrink-0 group-open:rotate-45 motion-safe:transition-transform"
                />
              </summary>
              <p className="max-w-xl pb-5 leading-relaxed text-muted-foreground">{answer}</p>
            </details>
          ))}
        </div>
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
            Mô tả việc cần sửa và đăng yêu cầu miễn phí trên Homivo.
          </p>
        </div>
        <Link
          to={newRequestLink(user)}
          className={buttonVariants({ size: 'lg', className: 'focus-visible:ring-primary' })}
        >
          {user && user.role !== 'CUSTOMER' ? 'Vào tài khoản' : 'Đăng yêu cầu sửa chữa'}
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
        <div className="grid gap-8 pb-8 sm:grid-cols-2 lg:grid-cols-[1.6fr_1fr_1fr_1fr]">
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
          <div>
            <h2 className="mb-1 text-sm font-bold text-primary">Hỗ trợ</h2>
            <Link to="/#cau-hoi" className={footerLink}>
              Câu hỏi thường gặp
            </Link>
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
