import { ArrowRight, Check } from 'lucide-react';
import { Link } from 'react-router';
import { IconTile } from '@/components/IconTile';
import { Button } from '@/components/ui/button';
import { categoryIcon } from '@/features/service-categories/lib/category-icon';
import type { useActiveServiceCategories } from '@/features/service-categories/api/use-active-service-categories';
import { ServicePhoto } from './ServicePhoto';
import { cn } from '@/lib/utils';

export function ServiceCategoryGrid({
  categories,
  selectedId,
  onSelect,
  getHref,
}: {
  categories: ReturnType<typeof useActiveServiceCategories>;
  selectedId?: string;
  onSelect?: (id: number) => void;
  /** Renders each category as a link, e.g. to start a request for it. */
  getHref?: (id: number) => string;
}) {
  const items = categories.data ?? [];
  return items.length > 0 ? (
    <ul
      className={
        getHref
          ? 'grid gap-4 sm:grid-cols-2 lg:grid-cols-4'
          : 'grid grid-cols-2 gap-3 md:grid-cols-4'
      }
    >
      {items.map(({ id, name, description }) => {
        const Icon = categoryIcon(name);
        const selected = selectedId === String(id);
        return (
          <li key={id} className="min-w-0">
            {getHref ? (
              <Link
                to={getHref(id)}
                className="group flex h-full overflow-hidden rounded-2xl border bg-card transition-[border-color,transform] outline-none hover:-translate-y-0.5 hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40 motion-reduce:transition-none motion-reduce:hover:translate-y-0 sm:flex-col"
              >
                <span className="relative w-1/3 shrink-0 overflow-hidden bg-secondary sm:aspect-[3/2] sm:w-full">
                  <ServicePhoto name={name} landscape />
                </span>
                <span className="relative flex flex-1 flex-col gap-2 p-4 sm:p-5 sm:pt-7">
                  <IconTile
                    icon={Icon}
                    className="absolute -top-6 left-5 hidden border-4 border-card sm:grid sm:size-12"
                  />
                  <span className="font-heading text-lg font-bold wrap-anywhere text-primary">
                    {name}
                  </span>
                  {description && (
                    <span className="text-sm leading-relaxed wrap-anywhere text-muted-foreground">
                      {description}
                    </span>
                  )}
                  <span className="mt-auto flex items-center gap-2 pt-2 text-sm font-semibold text-primary">
                    Gửi yêu cầu{' '}
                    <ArrowRight
                      aria-hidden="true"
                      className="size-4 transition-transform group-hover:translate-x-1 motion-reduce:transition-none motion-reduce:group-hover:translate-x-0"
                    />
                  </span>
                </span>
              </Link>
            ) : onSelect ? (
              <button
                type="button"
                aria-pressed={selected}
                onClick={() => onSelect(id)}
                className={cn(
                  'flex h-full min-h-31 w-full cursor-pointer flex-col items-start justify-between gap-3 rounded-2xl border p-3 text-left text-sm font-semibold text-primary transition-[background-color,border-color,transform] outline-none hover:-translate-y-0.5 hover:border-primary/40 focus-visible:ring-2 focus-visible:ring-ring motion-reduce:transition-none motion-reduce:hover:translate-y-0 sm:p-4',
                  selected ? 'border-primary bg-highlight/30' : 'bg-background',
                )}
              >
                <span className="flex w-full items-start justify-between gap-2">
                  <IconTile icon={Icon} />
                  {selected && (
                    <Check aria-hidden="true" className="size-4 shrink-0 text-primary" />
                  )}
                </span>
                <span className="wrap-anywhere">{name}</span>
              </button>
            ) : (
              <div className="grid h-full content-start gap-3 rounded-2xl border bg-card p-4">
                <IconTile icon={Icon} />
                <h2 className="font-semibold wrap-anywhere">{name}</h2>
                {description && (
                  <p className="text-sm wrap-anywhere text-muted-foreground">{description}</p>
                )}
              </div>
            )}
          </li>
        );
      })}
    </ul>
  ) : categories.isPending ? (
    <p
      role="status"
      className="grid min-h-32 items-center rounded-2xl border bg-background p-5 text-muted-foreground"
    >
      Đang tải danh mục dịch vụ…
    </p>
  ) : categories.isError ? (
    <div className="flex min-h-32 flex-wrap items-center justify-between gap-3 rounded-2xl border bg-background p-5">
      <p role="status">Chưa tải được danh mục dịch vụ. Vui lòng thử lại.</p>
      <Button
        variant="outline"
        disabled={categories.isFetching}
        onClick={() => void categories.refetch()}
      >
        {categories.isFetching ? 'Đang tải…' : 'Thử lại'}
      </Button>
    </div>
  ) : (
    <p
      role="status"
      className="grid min-h-32 items-center rounded-2xl border bg-background p-5 text-muted-foreground"
    >
      Hiện chưa có danh mục dịch vụ đang hoạt động.
    </p>
  );
}
