import { ClipboardPenLine, ListChecks, ReceiptText } from 'lucide-react';
import { useState } from 'react';
import { IconTile } from '@/components/IconTile';
import { cn } from '@/lib/utils';

const steps = [
  {
    title: 'Gửi yêu cầu miễn phí',
    description:
      'Mô tả sự cố, chọn địa điểm và thời gian thuận tiện. Bạn có thể gửi kèm ảnh để thợ dễ hình dung.',
    icon: ClipboardPenLine,
  },
  {
    title: 'So sánh báo giá, chọn thợ',
    description:
      'Xem tiền công, chi phí vật tư và đánh giá từ khách hàng trước khi chọn thợ và chốt lịch hẹn.',
    icon: ReceiptText,
  },
  {
    title: 'Kiểm tra và thanh toán',
    description:
      'Khi thợ sửa xong, bạn kiểm tra kết quả, xác nhận hoàn thành và thanh toán theo hóa đơn.',
    icon: ListChecks,
  },
];

export function HowItWorks() {
  return (
    <section id="cach-hoat-dong" aria-labelledby="process-title" className="scroll-mt-20">
      <div className="mx-auto grid max-w-7xl gap-8 px-5 py-14 sm:px-8 sm:py-18 lg:grid-cols-[2fr_3fr] lg:gap-16 lg:px-10">
        <h2
          id="process-title"
          className="text-3xl leading-tight font-bold text-primary sm:text-4xl lg:pt-5 lg:text-5xl"
        >
          Sửa chữa tại nhà <span className="block">trong 3 bước</span>
        </h2>
        <ol className="divide-y border-y">
          {steps.map(({ title, description, icon }, index) => (
            <li
              key={title}
              className="grid grid-cols-[auto_1fr] items-start gap-3 py-5 sm:grid-cols-[auto_auto_1fr] sm:gap-5 sm:py-6"
            >
              <span className="mt-0.5 min-w-7 text-lg font-semibold text-primary tabular-nums sm:text-xl">
                <span className="sr-only">Bước </span>
                {String(index + 1).padStart(2, '0')}
              </span>
              <IconTile icon={icon} className="hidden sm:grid" />
              <div>
                <h3 className="text-xl font-bold text-primary">{title}</h3>
                <p className="mt-1.5 max-w-lg text-sm leading-relaxed text-pretty text-muted-foreground sm:text-base">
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

const benefits = [
  {
    title: 'Chủ động chọn giờ hẹn',
    description:
      'Cho thợ biết việc cần sửa, địa điểm và khung giờ bạn rảnh để hai bên dễ chốt lịch.',
    image: '/images/homivo-schedule.webp',
    alt: 'Chọn ngày và giờ sửa chữa',
  },
  {
    title: 'Tìm đúng thợ trong khu vực',
    description:
      'Xem hồ sơ đã qua xét duyệt, chuyên môn và nhận xét của khách hàng trước khi chọn thợ.',
    image: '/images/homivo-profile.webp',
    alt: 'Hồ sơ và khu vực phục vụ của thợ',
  },
  {
    title: 'Rõ chi phí trước khi sửa',
    description:
      'So sánh báo giá, kiểm tra tiền công và hỏi thợ về chi phí vật tư trước khi quyết định.',
    image: '/images/homivo-quote.webp',
    alt: 'Báo giá chi tiết từ thợ',
  },
];

export function WhyHomivo() {
  const [selected, setSelected] = useState(benefits[0]);
  return (
    <section id="ve-homivo" aria-labelledby="benefits-title" className="relative scroll-mt-20">
      <div
        aria-hidden="true"
        className="benefits-circle absolute -right-[85%] -bottom-[60%] -z-10 h-[125%] w-[180%] rounded-full bg-secondary md:-right-[70%] md:-bottom-[110%] md:h-[220%] md:w-[118%]"
      />
      <div className="mx-auto max-w-7xl px-5 py-14 sm:px-8 lg:py-18">
        <h2 id="benefits-title" className="text-center text-3xl font-bold text-primary sm:text-5xl">
          An tâm sửa nhà cùng Homivo
        </h2>
        <p className="mx-auto mt-4 max-w-xl text-center leading-relaxed text-pretty text-muted-foreground">
          Từ chiếc tủ kẹt ngăn kéo đến vòi nước bị rò, bạn có thể chọn thợ, thống nhất chi phí và
          hẹn giờ sửa ngay trên Homivo.
        </p>
        <div className="mt-9 grid items-center gap-9 lg:grid-cols-[2fr_3.3fr] lg:gap-12 xl:gap-16">
          <div className="grid gap-2 sm:max-lg:grid-cols-3 lg:gap-3">
            {benefits.map((benefit) => (
              <button
                key={benefit.title}
                type="button"
                aria-pressed={selected === benefit}
                onClick={() => setSelected(benefit)}
                className={cn(
                  'cursor-pointer rounded-2xl border p-4 text-left transition-colors outline-none focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-offset-2 lg:p-5',
                  selected === benefit
                    ? 'border-primary bg-card text-primary'
                    : 'border-transparent text-muted-foreground hover:bg-secondary/60 hover:text-primary',
                )}
              >
                <span className="block text-xl font-semibold xl:text-2xl">{benefit.title}</span>
                <span className="mt-2 block leading-relaxed text-muted-foreground">
                  {benefit.description}
                </span>
              </button>
            ))}
          </div>
          <figure className="min-w-0">
            <div className="overflow-hidden rounded-2xl border bg-card shadow-xl shadow-primary/10">
              <div
                aria-hidden="true"
                className="flex items-center gap-1.5 border-b bg-background px-4 py-3"
              >
                <span className="size-2.5 rounded-full bg-primary/35" />
                <span className="size-2.5 rounded-full bg-primary/25" />
                <span className="size-2.5 rounded-full bg-primary/15" />
              </div>
              <img
                src={selected.image}
                alt={selected.alt}
                width={1590}
                height={930}
                loading="lazy"
                className="w-full"
              />
            </div>
          </figure>
        </div>
      </div>
    </section>
  );
}
