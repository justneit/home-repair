import { cva, type VariantProps } from 'class-variance-authority';
import type { ComponentProps } from 'react';
import { cn } from '@/lib/utils';

const badgeVariants = cva(
  'inline-flex w-fit shrink-0 items-center gap-1 rounded-full border px-2.5 py-0.5 text-xs font-semibold whitespace-nowrap [&>svg]:size-3.5',
  {
    variants: {
      variant: {
        default: 'border-transparent bg-primary text-primary-foreground',
        highlight: 'border-transparent bg-highlight text-highlight-foreground',
        outline: 'bg-card text-foreground',
        muted: 'border-transparent bg-muted text-muted-foreground',
        info: 'border-info/25 bg-info/8 text-info-strong',
        warning: 'border-warning/25 bg-warning/8 text-warning-strong',
        success: 'border-success/25 bg-success/8 text-success-strong',
        destructive: 'border-destructive/25 bg-destructive/8 text-destructive-strong',
      },
    },
    defaultVariants: { variant: 'default' },
  },
);

export function Badge({
  className,
  variant,
  ...props
}: ComponentProps<'span'> & VariantProps<typeof badgeVariants>) {
  return (
    <span data-slot="badge" className={cn(badgeVariants({ variant }), className)} {...props} />
  );
}
