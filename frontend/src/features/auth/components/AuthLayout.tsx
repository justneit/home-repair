import type { ReactNode } from 'react';
import { BrandLogo } from '@/components/BrandLogo';
import { Card } from '@/components/ui/card';

export function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <main className="grid min-h-svh grid-cols-1 place-items-center bg-linear-to-b from-worker-intro to-card px-3 py-4 sm:px-6 sm:py-8">
      <Card className="w-full max-w-lg gap-0 rounded-3xl border-border/40 bg-card p-0 lg:grid lg:max-w-5xl lg:grid-cols-[0.95fr_1.05fr] lg:p-3">
        <aside className="hidden overflow-hidden rounded-2xl bg-worker-intro text-primary lg:flex lg:flex-col">
          <div className="relative min-h-80 flex-1">
            <img
              src="/images/services/dien-dan-dung.png"
              alt="Thợ điện Homivo sửa ổ cắm điện trên tường"
              className="absolute inset-0 size-full object-cover object-[50%_22%]"
            />
          </div>
          <div className="p-9">
            <p className="font-heading text-4xl leading-tight font-extrabold tracking-tight">
              Tìm đúng thợ.
              <br />
              <span className="text-success-strong">An tâm sửa nhà.</span>
            </p>
            <p className="mt-4 leading-relaxed text-foreground">
              Gửi yêu cầu, so sánh báo giá và chọn thợ phù hợp với bạn.
            </p>
          </div>
        </aside>
        <div className="min-w-0 px-5 py-6 sm:px-8 lg:self-center lg:px-10">
          <BrandLogo className="mx-auto mb-4 flex" />
          {children}
        </div>
      </Card>
    </main>
  );
}
