import { cva, type VariantProps } from 'class-variance-authority';
import type { LucideIcon } from 'lucide-react';
import { cn } from '@/lib/utils';

const iconTileVariants = cva('grid shrink-0 place-items-center rounded-xl', {
  variants: {
    tone: {
      default: 'bg-secondary text-primary',
      primary: 'bg-primary text-highlight',
      highlight: 'bg-highlight text-highlight-foreground',
    },
    size: {
      default: 'size-10 [&>svg]:size-5',
      lg: 'size-12 [&>svg]:size-6',
    },
  },
  defaultVariants: { tone: 'default', size: 'default' },
});

/** Lucide icon on a rounded square: the standard way to give a card or option an icon. */
export function IconTile({
  icon: Icon,
  tone,
  size,
  className,
}: { icon: LucideIcon; className?: string } & VariantProps<typeof iconTileVariants>) {
  return (
    <span className={cn(iconTileVariants({ tone, size }), className)}>
      <Icon aria-hidden="true" />
    </span>
  );
}
