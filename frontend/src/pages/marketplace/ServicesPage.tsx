import { WorkerDirectory } from '@/features/reviews/Reputation';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { buttonVariants } from '@/components/ui/button';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { newRequestLink } from '@/features/landing/landing-links';
import { useActiveServiceCategories } from '@/features/service-categories/api/use-active-service-categories';
import { ServiceCategoryGrid } from '@/features/service-categories/components/ServiceCategoryGrid';

export function ServicesPage() {
  const { user } = useAuth();
  const categories = useActiveServiceCategories();
  return (
    <section className="mx-auto grid max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <PageHeader
        title="Dịch vụ sửa chữa"
        description="Chọn dịch vụ phù hợp để đăng yêu cầu sửa chữa miễn phí."
        actions={
          <>
            <Link to="/workers" className={buttonVariants({ variant: 'outline' })}>
              Tìm thợ
            </Link>
            <Link to={newRequestLink(user)} className={buttonVariants({ variant: 'highlight' })}>
              Đăng yêu cầu
            </Link>
          </>
        }
      />
      <ServiceCategoryGrid categories={categories} getHref={(id) => newRequestLink(user, id)} />
      <WorkerDirectory preview />
    </section>
  );
}
