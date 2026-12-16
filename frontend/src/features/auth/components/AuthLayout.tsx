import { BadgeCheck, MapPin, ReceiptText } from 'lucide-react';
import type { ReactNode } from 'react';
import { BrandLogo } from '@/components/BrandLogo';

const HIGHLIGHTS = [
  { icon: MapPin, text: 'Kết nối nhanh với thợ sửa chữa gần bạn' },
  { icon: ReceiptText, text: 'Báo giá minh bạch trước khi làm' },
  { icon: BadgeCheck, text: 'Thợ chủ động nhận việc phù hợp' },
];

export function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <div className="grid min-h-svh bg-background lg:grid-cols-[minmax(0,5fr)_minmax(0,7fr)]">
      <aside className="hidden p-3 lg:block">
        <div className="sticky top-3 flex h-[calc(100svh-1.5rem)] flex-col justify-between overflow-hidden rounded-3xl bg-primary p-10 text-primary-foreground">
          <BrandLogo inverted />
          <div className="grid gap-8">
            <p className="font-heading text-4xl leading-[1.15] font-bold tracking-tight text-balance xl:text-5xl">
              Sửa chữa nhà cửa, <span className="text-highlight">đơn giản</span> và đáng tin cậy.
            </p>
            <ul className="grid gap-3">
              {HIGHLIGHTS.map(({ icon: Icon, text }) => (
                <li
                  key={text}
                  className="flex items-center gap-3 rounded-2xl border border-primary-foreground/10 bg-primary-hover/60 p-4"
                >
                  <span className="grid size-9 shrink-0 place-items-center rounded-xl bg-highlight text-highlight-foreground">
                    <Icon className="size-4" aria-hidden="true" />
                  </span>
                  <span className="text-sm text-primary-foreground/90">{text}</span>
                </li>
              ))}
            </ul>
          </div>
          <p className="text-sm text-primary-foreground/60">© Homivo</p>
        </div>
      </aside>

      <main className="flex flex-col items-center justify-center gap-8 px-4 py-10 sm:px-8">
        <div className="lg:hidden">
          <BrandLogo />
        </div>
        {/* Widens automatically for the multi-step worker registration (data-wide). */}
        <div className="w-full max-w-md has-[[data-wide]]:max-w-3xl">{children}</div>
      </main>
    </div>
  );
}
