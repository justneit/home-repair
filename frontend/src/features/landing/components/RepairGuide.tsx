import { ArrowRight, Bell, CircleCheck, Droplets, MessageCircle, Star } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link } from 'react-router';
import { buttonVariants } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { newRequestLink } from '@/features/landing/landing-links';
import { cn } from '@/lib/utils';

const steps = [
  {
    title: 'Mô tả việc cần sửa',
    description:
      'Chọn dịch vụ và kể ngắn gọn sự cố bạn gặp. Thêm ảnh, địa chỉ và khung giờ thuận tiện để thợ dễ hình dung công việc và báo giá.',
    screen: 'Gửi yêu cầu sửa chữa',
    preview: (
      <div className="grid gap-[1.5cqw]">
        <p className="flex items-center gap-[1cqw] font-semibold">
          <Droplets className="size-[3cqw]" /> Sửa chữa đường nước
        </p>
        <p className="rounded-[1cqw] border border-input p-[1.5cqw]">
          Vòi nước bếp vẫn nhỏ giọt dù tôi đã khóa chặt.
        </p>
        <span className="justify-self-end rounded-full bg-highlight px-[3cqw] py-[0.8cqw] font-semibold text-highlight-foreground">
          Tiếp tục
        </span>
      </div>
    ),
  },
  {
    title: 'So sánh báo giá và chọn thợ',
    description:
      'Xem tiền công, chi phí vật tư và đánh giá của khách hàng. Nếu còn thắc mắc, hãy nhắn cho thợ trước khi đồng ý với báo giá và lịch hẹn.',
    screen: 'Báo giá sửa vòi nước bếp',
    preview: (
      <div className="grid grid-cols-2 gap-[2cqw]">
        {[
          ['Thợ Minh', '4,9', '180.000 đ'],
          ['Thợ An', '4,8', '200.000 đ'],
        ].map(([name, rating, price], index) => (
          <div
            key={name}
            className={cn(
              'rounded-[1.5cqw] border p-[2cqw]',
              index === 0 && 'border-primary bg-highlight/20',
            )}
          >
            <p className="flex items-center justify-between font-semibold">
              {name}
              <span className="flex items-center gap-[0.5cqw] text-[2cqw]">
                <Star className="size-[2cqw] fill-primary" />
                {rating}
              </span>
            </p>
            <p className="my-[1.5cqw] text-[3cqw] font-bold">{price}</p>
            <p
              className={cn(
                'rounded-full py-[0.7cqw] text-center text-[2cqw] font-semibold',
                index === 0 ? 'bg-highlight text-highlight-foreground' : 'bg-secondary',
              )}
            >
              Chọn thợ
            </p>
          </div>
        ))}
      </div>
    ),
  },
  {
    title: 'Kiểm tra và thanh toán',
    description:
      'Sau khi thợ sửa xong, hãy mở và khóa vòi để kiểm tra xem nước còn rò không. Khi đã hài lòng, bạn xác nhận hoàn thành, thanh toán và đánh giá thợ.',
    screen: 'Hóa đơn sửa chữa',
    preview: (
      <div className="grid gap-[1.5cqw]">
        <p className="flex justify-between">
          Tiền công <span>150.000 đ</span>
        </p>
        <p className="flex justify-between">
          Vật tư <span>30.000 đ</span>
        </p>
        <p className="flex justify-between border-t pt-[1.5cqw] font-bold">
          Tổng cộng <span>180.000 đ</span>
        </p>
        <p className="flex items-center gap-[1cqw] text-success-strong">
          <CircleCheck className="size-[3cqw]" /> Đã thanh toán
        </p>
      </div>
    ),
  },
];

function DesktopPreview({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div
      aria-hidden="true"
      className="@container mx-auto w-full max-w-[38rem] overflow-hidden rounded-3xl bg-primary text-primary select-none"
    >
      <div className="mx-[7cqw] mt-[9cqw] overflow-hidden rounded-t-[3cqw] bg-background text-[2.6cqw] leading-[1.4]">
        <div className="flex items-center justify-between border-b bg-card px-[3cqw] py-[1cqw] text-[2cqw] font-semibold">
          <img
            src="/images/logo-homivo.webp"
            alt=""
            width={504}
            height={168}
            className="w-[15cqw]"
          />
          <span>Dịch vụ</span>
          <span>Cách hoạt động</span>
          <span className="rounded-full bg-highlight px-[1.5cqw] py-[0.8cqw] text-highlight-foreground">
            Yêu cầu của tôi
          </span>
          <MessageCircle className="size-[2.6cqw]" />
          <Bell className="size-[2.6cqw]" />
        </div>
        <div className="mx-auto min-h-[48cqw] w-[82%] py-[5cqw]">
          <p className="mb-[2cqw] font-heading text-[3.5cqw] font-extrabold">{title}</p>
          <div className="rounded-[2cqw] border bg-card p-[3cqw]">{children}</div>
        </div>
      </div>
    </div>
  );
}

export function RepairGuide() {
  const { user } = useAuth();
  return (
    <ol
      aria-label="Các bước sửa chữa trên Homivo"
      className="mx-auto mt-16 grid max-w-[75rem] gap-18 pb-10 sm:mt-24 lg:mt-36 lg:gap-32"
    >
      {steps.map(({ title, description, screen, preview }, index) => (
        <li key={title} className="grid items-center gap-7 md:grid-cols-2 md:gap-12 xl:gap-20">
          <div className={index === 1 ? 'md:order-last' : undefined}>
            <DesktopPreview title={screen}>{preview}</DesktopPreview>
          </div>
          <div>
            <p className="mb-3 text-sm font-semibold tracking-widest text-success-strong uppercase">
              Bước 0{index + 1}
            </p>
            <h2 className="text-3xl leading-tight font-extrabold text-primary lg:text-5xl">
              {title}
            </h2>
            <p className="mt-5 max-w-lg text-base leading-relaxed text-primary/80 lg:mt-8 lg:text-xl">
              {description}
            </p>
            {index === 0 && (!user || user.role === 'CUSTOMER') && (
              <Link
                to={newRequestLink(user)}
                className={buttonVariants({
                  variant: 'secondary',
                  size: 'lg',
                  className: 'mt-7 lg:mt-10',
                })}
              >
                Gửi yêu cầu sửa chữa <ArrowRight aria-hidden="true" />
              </Link>
            )}
          </div>
        </li>
      ))}
    </ol>
  );
}
