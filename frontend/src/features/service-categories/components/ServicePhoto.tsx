import { categoryPhoto } from '@/features/service-categories/lib/category-icon';

export function ServicePhoto({ name, landscape = false }: { name: string; landscape?: boolean }) {
  const { src, focus } = categoryPhoto(name);

  return (
    <img
      src={src}
      alt=""
      loading="lazy"
      className="absolute inset-0 size-full object-cover"
      style={{ objectPosition: landscape ? `50% ${focus}%` : 'top' }}
    />
  );
}
