import { PageHeader } from '@/components/PageHeader';
import { ComingSoon } from '@/features/marketplace/components/ComingSoon';

export function CustomerAccountPage({ title }: { title: string }) {
  return (
    <section className="grid min-w-0 gap-6">
      <PageHeader title={title} />
      <ComingSoon />
    </section>
  );
}
