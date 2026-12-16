import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { buttonVariants } from '@/components/ui/button';
import { ComingSoon } from '@/features/marketplace/components/ComingSoon';

export function MarketplacePage({
  title,
  backTo,
  backLabel,
}: {
  title: string;
  backTo: string;
  backLabel: string;
}) {
  return (
    <section className="mx-auto grid max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <PageHeader title={title} />
      <ComingSoon>
        <Link to={backTo} className={buttonVariants({ variant: 'outline' })}>
          {backLabel}
        </Link>
      </ComingSoon>
    </section>
  );
}
