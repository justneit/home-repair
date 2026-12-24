import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { ServicePhoto } from '@/features/service-categories/components/ServicePhoto';
import type { ServiceCategory } from '@/features/service-categories/types/service-category';

const angles = ['-rotate-2', 'rotate-1', '-rotate-3', 'rotate-2'];

export function ServiceGallery({
  items,
  getHref,
}: {
  items: ServiceCategory[];
  getHref: (id: number) => string;
}) {
  const list = useRef<HTMLUListElement>(null);
  const [paused, setPaused] = useState(false);
  const count = items.length;
  // Nine extra cards cover the widest track (144rem) while the last card leaves.
  const cards =
    count > 1 ? [...items, ...Array.from({ length: 9 }, (_, i) => items[i % count])] : items;

  useEffect(() => {
    const track = list.current;
    if (!track || paused || count < 2) return;
    const motion = window.matchMedia('(prefers-reduced-motion: reduce)');
    let frame: number;
    let previous = 0;
    let fraction = 0;
    let width = 0;

    function measure() {
      if (!track) return;
      width =
        track.children[count].getBoundingClientRect().left -
        track.children[0].getBoundingClientRect().left;
    }

    function advance(now: number) {
      if (!track) return;
      const elapsed = previous ? Math.min(now - previous, 64) : 0;
      previous = now;
      if (width > 0 && !track.matches(':focus-within')) {
        // Preserve subpixel progress even when the browser rounds scrollLeft.
        const next = (track.scrollLeft + fraction + elapsed * 0.04) % width;
        track.scrollLeft = next;
        fraction = next - track.scrollLeft;
      }
      frame = requestAnimationFrame(advance);
    }

    function start() {
      cancelAnimationFrame(frame);
      previous = 0;
      if (motion.matches) return;
      measure();
      frame = requestAnimationFrame(advance);
    }
    start();
    window.addEventListener('resize', measure);
    motion.addEventListener('change', start);
    return () => {
      cancelAnimationFrame(frame);
      window.removeEventListener('resize', measure);
      motion.removeEventListener('change', start);
    };
  }, [count, paused]);

  return (
    <ul
      ref={list}
      onPointerEnter={(event) => {
        if (event.pointerType === 'mouse') setPaused(true);
      }}
      onPointerLeave={() => setPaused(false)}
      onPointerDown={() => setPaused(true)}
      onPointerUp={(event) => {
        if (event.pointerType !== 'mouse') setPaused(false);
      }}
      onPointerCancel={() => setPaused(false)}
      aria-labelledby="service-title"
      className="mx-auto flex max-w-[144rem] [scrollbar-width:none] justify-center-safe gap-5 overflow-x-auto py-5 motion-reduce:snap-x motion-reduce:snap-mandatory motion-reduce:px-6 sm:gap-7"
    >
      {cards.map(({ id, name }, index) => (
        <li
          key={index < count ? id : 'copy-' + index}
          aria-hidden={index >= count || undefined}
          className={`w-[min(68vw,16rem)] shrink-0 snap-start ${index >= count ? 'motion-reduce:hidden' : ''}`}
        >
          <Link
            to={getHref(id)}
            tabIndex={index >= count ? -1 : undefined}
            className={`relative flex aspect-4/5 items-end overflow-hidden rounded-lg bg-primary transition-transform outline-none hover:rotate-0 focus-visible:rotate-0 focus-visible:ring-3 focus-visible:ring-ring focus-visible:ring-offset-4 motion-reduce:rotate-0 motion-reduce:transition-none ${angles[(index % count) % angles.length]}`}
          >
            <ServicePhoto name={name} />
            <span className="relative w-full bg-primary/80 px-5 py-5 text-lg font-semibold wrap-anywhere text-primary-foreground">
              {name}
              <span className="sr-only">Gửi yêu cầu</span>
            </span>
          </Link>
        </li>
      ))}
    </ul>
  );
}
