import { categoryPhoto } from '@/features/service-categories/lib/category-icon';

export function ServicePhoto({ name, landscape = false }: { name: string; landscape?: boolean }) {
  const cell = categoryPhoto(name);
  if (cell === undefined) {
    return (
      <img
        src="/images/homivo-detail.webp"
        alt=""
        loading="lazy"
        className="absolute inset-0 size-full object-cover"
      />
    );
  }
  // In the wide cards, keep the tools in frame for each trade.
  const focus = landscape ? [28, 72, 15, 28, 50, 16, 60, 28][cell] : 50;
  // Leave a small bleed around each cell so neighboring photos never show at the edges.
  return (
    <span
      className="absolute left-1/2 aspect-4/5 min-h-full min-w-full"
      style={{ top: focus + '%', translate: '-50% -' + focus + '%' }}
    >
      <span
        aria-hidden="true"
        className="absolute -inset-[1%] bg-[url('/images/homivo-services.webp')] bg-size-[400%_200%]"
        style={{ backgroundPosition: `${((cell % 4) * 100) / 3}% ${cell < 4 ? 0 : 100}%` }}
      />
    </span>
  );
}
