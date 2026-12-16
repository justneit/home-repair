import { ClipboardPenLine } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useNavigate } from 'react-router';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { newRequestLink } from '@/features/landing/landing-links';
import { useActiveServiceCategories } from '@/features/service-categories/api/use-active-service-categories';
import { ServiceCategoryGrid } from '@/features/service-categories/components/ServiceCategoryGrid';

export function ServiceDiscovery() {
  const { user } = useAuth();
  const categories = useActiveServiceCategories();
  const navigate = useNavigate();
  const [categoryId, setCategoryId] = useState('');
  const items = categories.data ?? [];
  const selectedId = items.some((item) => String(item.id) === categoryId) ? categoryId : '';

  function handleStart(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    void navigate(newRequestLink(user, selectedId ? Number(selectedId) : undefined));
  }

  return (
    <>
      <section
        aria-labelledby="landing-title"
        className="mx-auto max-w-7xl px-5 pt-7 pb-12 sm:px-8 sm:pt-11 sm:pb-16 lg:px-10 lg:pt-9 lg:pb-20"
      >
        <div className="grid gap-8 lg:grid-cols-[1fr_1.05fr] lg:items-center lg:gap-10 xl:gap-14">
          <div>
            <p className="mb-5 flex items-center gap-2.5 text-xs font-bold tracking-[0.13em] text-primary uppercase sm:text-sm">
              <span aria-hidden="true" className="h-px w-7 bg-primary" />
              Dịch vụ sửa chữa nhà cửa
            </p>
            <h1
              id="landing-title"
              className="text-[clamp(2.65rem,6vw,5rem)] leading-[1.07] font-bold tracking-[-0.065em] text-primary"
            >
              Việc nhà khó,{' '}
              <span className="inline-block rounded-xl bg-highlight px-2 pb-[0.09em] text-highlight-foreground sm:px-3">
                có Homivo lo.
              </span>
            </h1>
            <p className="mt-5 max-w-[32rem] text-base leading-relaxed text-muted-foreground sm:text-lg">
              Từ điện nước đến nội thất, Homivo giúp bạn chọn đúng dịch vụ cho việc cần sửa.
            </p>
            <p className="mt-2 max-w-[32rem] text-sm leading-relaxed text-muted-foreground">
              Đăng yêu cầu miễn phí, không cần thanh toán trước.
            </p>

            <form
              onSubmit={handleStart}
              aria-label="Đăng yêu cầu sửa chữa"
              className="mt-6 grid gap-3 rounded-2xl border bg-card p-3 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-end sm:p-4"
            >
              <div className="grid min-w-0 content-start gap-1.5">
                <Label htmlFor="landing-category">Bạn cần sửa gì?</Label>
                <NativeSelect
                  id="landing-category"
                  value={selectedId}
                  disabled={items.length === 0}
                  onChange={(event) => setCategoryId(event.target.value)}
                >
                  <option value="">
                    {categories.isPending
                      ? 'Đang tải dịch vụ…'
                      : items.length
                        ? 'Chọn dịch vụ'
                        : 'Chưa có lựa chọn'}
                  </option>
                  {items.map(({ id, name }) => (
                    <option key={id} value={id}>
                      {name}
                    </option>
                  ))}
                </NativeSelect>
              </div>
              <Button type="submit" variant="highlight" size="lg" className="rounded-lg">
                <ClipboardPenLine aria-hidden="true" /> Đăng yêu cầu miễn phí
              </Button>
            </form>
            <a
              href="#dich-vu"
              className="mt-3 inline-flex min-h-10 items-center rounded-sm text-sm font-semibold text-primary underline underline-offset-4 hover:no-underline"
            >
              Khám phá danh mục dịch vụ
            </a>
          </div>

          <div className="relative overflow-hidden rounded-3xl bg-secondary max-sm:aspect-[4/3] sm:max-lg:aspect-[16/10] lg:min-h-[34rem] lg:self-stretch">
            <img
              src="/images/homivo-hero.webp"
              srcSet="/images/homivo-hero-640.webp 640w, /images/homivo-hero.webp 1200w"
              sizes="(min-width: 1280px) 590px, (min-width: 1024px) 50vw, (min-width: 640px) calc(100vw - 64px), calc(100vw - 40px)"
              width={1200}
              height={900}
              fetchPriority="high"
              alt="Thợ sửa chữa đang chỉnh ngăn kéo trong căn bếp sáng với tủ gỗ"
              className="absolute inset-0 size-full object-cover object-[60%_50%]"
            />
          </div>
        </div>
      </section>

      <section
        id="dich-vu"
        aria-labelledby="service-title"
        className="scroll-mt-20 border-y bg-card"
      >
        <div className="mx-auto max-w-7xl px-5 py-13 sm:px-8 sm:py-17 lg:px-10">
          <div className="mb-7 grid gap-3 md:grid-cols-[1fr_minmax(16rem,25rem)] md:items-end">
            <h2 id="service-title" className="text-3xl font-bold text-primary sm:text-4xl">
              Bạn cần sửa gì hôm nay?
            </h2>
            <p className="max-w-lg text-base leading-relaxed text-muted-foreground md:justify-self-end">
              Chọn một danh mục để bắt đầu đăng yêu cầu sửa chữa.
            </p>
          </div>

          <ServiceCategoryGrid categories={categories} getHref={(id) => newRequestLink(user, id)} />
        </div>
      </section>
    </>
  );
}
