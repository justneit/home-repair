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
import { categoryIcon } from '@/features/service-categories/lib/category-icon';
import { ServiceGallery } from './ServiceGallery';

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
      {/* Reserve the sticky header height (h-18 / lg:h-20) and its bottom border. */}
      <section
        aria-labelledby="landing-title"
        className="bg-linear-to-br from-success/10 via-info/5 to-card"
      >
        <div className="mx-auto grid min-h-[calc(100svh-4.5rem-1px)] max-w-[90rem] gap-3 px-5 py-4 max-lg:grid-rows-[auto_1fr] sm:gap-6 sm:px-8 sm:py-6 lg:min-h-[calc(100svh-5rem-1px)] lg:grid-cols-[1.15fr_1fr] lg:items-center lg:gap-10 lg:px-10 lg:py-[4svh] xl:gap-14">
          <div className="@container min-w-0">
            <h1
              id="landing-title"
              className="text-[clamp(1.75rem,10.2cqw,4.5rem)] leading-[1.18] font-bold tracking-[-0.055em] text-primary"
            >
              Nhà có vấn đề,{' '}
              <span className="mt-[0.1em] block text-success">Homivo có giải pháp.</span>
            </h1>
            <p className="mt-5 max-w-[39rem] text-base leading-relaxed text-primary/75 sm:text-xl">
              Từ điện, nước đến nội thất và thiết bị gia dụng, Homivo kết nối bạn với thợ sửa chữa
              phù hợp, nhanh chóng và đáng tin cậy.
            </p>
            <p className="mt-2 max-w-[39rem] text-sm leading-relaxed text-primary/75 sm:text-base">
              Gửi yêu cầu hoàn toàn miễn phí – Chỉ thanh toán khi sử dụng dịch vụ.
            </p>

            <form
              onSubmit={handleStart}
              aria-label="Gửi yêu cầu sửa chữa"
              className="mt-7 grid max-w-lg gap-4 sm:mt-9 sm:gap-5"
            >
              <div className="grid min-w-0 content-start gap-2.5 sm:gap-3">
                <Label className="text-base leading-snug sm:text-lg" htmlFor="landing-category">
                  Bạn đang cần sửa chữa gì?
                </Label>
                <NativeSelect
                  id="landing-category"
                  className="landing-category h-12 items-center rounded-xl pl-4 text-primary sm:h-13 md:text-base"
                  value={selectedId}
                  disabled={items.length === 0}
                  onChange={(event) => setCategoryId(event.target.value)}
                >
                  <option value="" hidden={!selectedId}>
                    {categories.isPending
                      ? 'Đang tải dịch vụ…'
                      : items.length
                        ? selectedId
                          ? 'Bỏ chọn dịch vụ'
                          : 'Chọn hạng mục dịch vụ'
                        : 'Chưa có lựa chọn'}
                  </option>
                  {items.map(({ id, name }) => {
                    const Icon = categoryIcon(name);
                    return (
                      <option key={id} value={id}>
                        <Icon
                          aria-hidden="true"
                          className="size-8 shrink-0 rounded-lg bg-secondary p-1.5"
                        />
                        {name}
                      </option>
                    );
                  })}
                </NativeSelect>
              </div>
              <Button
                type="submit"
                variant="highlight"
                size="lg"
                className="h-auto min-h-13 rounded-xl px-3 py-3 text-sm whitespace-normal sm:min-h-14 sm:gap-3 sm:text-lg"
              >
                <ClipboardPenLine className="size-5" aria-hidden="true" /> Gửi yêu cầu sửa chữa miễn
                phí
              </Button>
            </form>
          </div>

          <div className="relative min-h-32 overflow-hidden rounded-3xl bg-secondary shadow-xl shadow-primary/15 sm:min-h-[24svh] lg:min-h-[min(72svh,42rem)] lg:self-stretch">
            <img
              src="/images/homivo-hero.webp"
              srcSet="/images/homivo-hero-640.webp 640w, /images/homivo-hero.webp 1200w"
              sizes="(min-width: 1440px) 607px, (min-width: 1024px) 46vw, (min-width: 640px) calc(100vw - 64px), calc(100vw - 40px)"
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
        <div className="py-14 sm:py-20 lg:py-24">
          <h2
            id="service-title"
            className="mb-8 px-5 text-center text-3xl leading-tight font-bold tracking-normal text-primary sm:mb-12 sm:text-4xl lg:mb-16 lg:text-5xl"
          >
            Hệ sinh thái dịch vụ <span className="block">cho gia đình cuộc sống thảnh thơi</span>
          </h2>
          {items.length ? (
            <ServiceGallery items={items} getHref={(id) => newRequestLink(user, id)} />
          ) : (
            <div className="mx-auto max-w-7xl px-5">
              <ServiceCategoryGrid categories={categories} />
            </div>
          )}
        </div>
      </section>
    </>
  );
}
