import { ArrowRight, BadgeCheck, MessageSquareWarning, Star, Wrench } from 'lucide-react';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { buttonVariants } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { RepairGuide } from '@/features/landing/components/RepairGuide';
import { newRequestLink } from '@/features/landing/landing-links';

export function HowItWorksPage() {
  const { user } = useAuth();

  return (
    <div className="mx-auto max-w-[88rem] px-5 py-6 sm:px-8 sm:py-12 lg:px-10 lg:pb-24">
      <div className="grid items-center gap-10 rounded-3xl bg-primary p-6 text-primary-foreground sm:p-12 lg:grid-cols-2 lg:gap-14 lg:p-[6%]">
        <div>
          <PageHeader
            title={
              <>
                Gửi yêu cầu. <span className="block">Nhận báo giá.</span> Chọn thợ.
              </>
            }
            description="Mô tả việc cần sửa để nhận báo giá từ thợ trong khu vực. Bạn so sánh chi phí, chọn thợ và hẹn giờ sửa ngay trên Homivo."
            className="[&_h1]:text-4xl [&_h1]:leading-[1.14] [&_h1]:font-extrabold [&_h1]:tracking-tight sm:[&_h1]:text-6xl lg:[&_h1]:text-[clamp(3rem,5vw,4.5rem)] [&_p]:max-w-lg [&_p]:leading-relaxed [&_p]:text-primary-foreground/90 sm:[&_p]:text-xl [&>div]:gap-6"
          />
          <Link
            to={newRequestLink(user)}
            className={buttonVariants({
              variant: 'highlight',
              size: 'lg',
              className:
                'mt-8 h-auto min-h-13 gap-4 px-5 py-3 text-center whitespace-normal focus-visible:ring-highlight/60 sm:mt-12 sm:min-h-14 sm:px-7',
            })}
          >
            {user && user.role !== 'CUSTOMER' ? 'Vào tài khoản' : 'Gửi yêu cầu miễn phí'}
            <ArrowRight aria-hidden="true" className="size-5" />
          </Link>
        </div>
        <div className="relative rounded-3xl bg-secondary p-1.5 pb-[11%]">
          <img
            src="/images/homivo-worker.webp"
            width={960}
            height={720}
            alt="Thợ sửa chữa chuẩn bị dụng cụ tại nhà khách hàng"
            className="aspect-[5/4] w-full rounded-2xl object-cover"
          />
          <Wrench
            aria-hidden="true"
            strokeWidth={1}
            className="absolute right-[8%] -bottom-[4%] size-[32%] rotate-[20deg] fill-highlight text-primary"
          />
        </div>
      </div>
      <RepairGuide />
      <section
        aria-labelledby="support-title"
        className="mx-auto mt-10 grid max-w-[75rem] gap-10 pb-10 text-primary sm:mt-16 lg:mt-28 lg:grid-cols-2 lg:items-center lg:gap-16 lg:pb-16 xl:gap-24"
      >
        <div>
          <h2 id="support-title" className="text-3xl leading-tight font-extrabold lg:text-5xl">
            An tâm vì đã có chúng tôi đồng hành
          </h2>
          <p className="mt-5 max-w-xl leading-relaxed text-primary/80 lg:mt-8 lg:text-xl">
            Dù bạn là người đăng việc hay người nhận thực hiện công việc, Homivo luôn sẵn sàng hỗ
            trợ để bạn an tâm trong từng bước.
          </p>
          <Link
            to="/#ve-homivo"
            className={buttonVariants({
              variant: 'secondary',
              size: 'lg',
              className: 'mt-7 lg:mt-10',
            })}
          >
            Vì sao chọn Homivo?
          </Link>
        </div>
        <div className="grid gap-8 sm:grid-cols-2 xl:gap-12">
          <div className="flex gap-3">
            <BadgeCheck aria-hidden="true" className="mt-1 size-5 shrink-0" />
            <div>
              <h3 className="text-xl font-bold">Hồ sơ đã xét duyệt</h3>
              <p className="mt-2 leading-relaxed text-primary/80">
                Homivo kiểm tra giấy tờ tùy thân và hồ sơ nghề nghiệp của thợ trước khi họ nhận
                việc.
              </p>
            </div>
          </div>
          <div className="flex gap-3">
            <MessageSquareWarning aria-hidden="true" className="mt-1 size-5 shrink-0" />
            <div>
              <h3 className="text-xl font-bold">Hỗ trợ khiếu nại</h3>
              <p className="mt-2 leading-relaxed text-primary/80">
                Nếu kết quả sửa chữa chưa đúng thỏa thuận, bạn có thể mở khiếu nại ngay trong lịch
                hẹn để Homivo xem xét.
              </p>
            </div>
          </div>
        </div>
      </section>
      <section
        aria-labelledby="reviews-title"
        className="mx-auto mt-10 grid max-w-[75rem] items-center gap-10 pb-10 text-primary sm:mt-16 md:grid-cols-2 lg:mt-24 lg:gap-20 xl:gap-28"
      >
        <figure className="relative mx-auto w-full max-w-[34rem] px-[9%] pt-8 pb-20 sm:pb-16">
          <img
            src="/images/homivo-hero-640.webp"
            alt="Thợ đang sửa ngăn kéo tủ bếp"
            width={640}
            height={480}
            loading="lazy"
            className="aspect-[15/14] w-full rounded-3xl object-cover object-[60%_center]"
          />
          <figcaption>
            <div className="absolute top-0 left-0 rounded-2xl bg-card p-3 shadow-lg shadow-primary/10 sm:p-5">
              <p className="flex items-center gap-2 text-2xl font-bold sm:text-3xl">
                4,9{' '}
                <Star aria-hidden="true" className="size-5 fill-success text-success sm:size-6" />
              </p>
              <p className="mt-1 text-sm font-semibold sm:text-base">Điểm trung bình</p>
              <p className="mt-1 text-xs text-muted-foreground sm:text-sm">
                48 đánh giá · Minh họa
              </p>
            </div>
            <div className="absolute right-0 bottom-0 w-[85%] max-w-xs rounded-2xl bg-card p-4 shadow-lg shadow-primary/10 sm:p-5">
              <p className="flex items-center gap-2 text-sm font-bold sm:text-base">
                <span
                  aria-hidden="true"
                  className="grid size-7 place-items-center rounded-full bg-secondary text-xs"
                >
                  MA
                </span>
                Minh Anh
              </p>
              <blockquote className="mt-2 text-sm leading-relaxed text-primary/80 sm:text-base">
                “Anh thợ đến đúng hẹn, thay ray tủ và dọn sạch mạt gỗ. Ngăn kéo giờ nhẹ tênh!”
              </blockquote>
            </div>
          </figcaption>
        </figure>
        <div>
          <h2 id="reviews-title" className="text-3xl leading-tight font-extrabold lg:text-5xl">
            Điểm số và nhận xét
          </h2>
          <p className="mt-5 max-w-xl leading-relaxed text-primary/80 lg:mt-8 lg:text-xl">
            Thợ có đến đúng hẹn, giải thích rõ chi phí và dọn dẹp sau khi sửa? Hãy xem điểm đánh giá
            và đọc chia sẻ của những khách hàng đã thuê thợ. Kết hợp với kinh nghiệm và chuyên môn
            trên hồ sơ, bạn sẽ dễ chọn được người phù hợp với việc cần sửa.
          </p>
          <Link
            to={newRequestLink(user)}
            className={buttonVariants({
              variant: 'secondary',
              size: 'lg',
              className: 'mt-7 lg:mt-10',
            })}
          >
            {user && user.role !== 'CUSTOMER' ? 'Vào tài khoản' : 'Bắt đầu miễn phí'}
          </Link>
        </div>
      </section>
    </div>
  );
}
