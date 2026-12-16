import { Link } from 'react-router';
import { cn } from '@/lib/utils';

interface BrandLogoProps {
  to?: string;
  /** Use on dark (primary) surfaces. */
  inverted?: boolean;
  /** Hide the wordmark below the sm breakpoint. */
  compactOnMobile?: boolean;
  wordmarkOnly?: boolean;
  className?: string;
}

/** Brand mark + wordmark, linked to `to`. The single source of the logo across layouts. */
export function BrandLogo({
  to = '/',
  inverted = false,
  compactOnMobile = false,
  wordmarkOnly = false,
  className,
}: BrandLogoProps) {
  return (
    <Link
      to={to}
      aria-label="Homivo"
      className={cn(
        'inline-flex min-h-11 w-fit shrink-0 items-center rounded-xl outline-none focus-visible:ring-[3px]',
        inverted ? 'focus-visible:ring-highlight/60' : 'focus-visible:ring-ring/40',
        inverted && !wordmarkOnly && 'bg-card px-2',
        className,
      )}
    >
      {wordmarkOnly ? (
        <span
          className={cn(
            'font-heading text-xl font-extrabold',
            inverted ? 'text-highlight' : 'text-primary',
          )}
        >
          homivo.
        </span>
      ) : (
        <span className={cn('block overflow-hidden', compactOnMobile ? 'w-12 sm:w-42' : 'w-42')}>
          <img
            src="/images/logo-homivo.webp"
            alt="Homivo"
            width={504}
            height={168}
            className="h-14 w-42 max-w-none object-contain"
          />
        </span>
      )}
    </Link>
  );
}
