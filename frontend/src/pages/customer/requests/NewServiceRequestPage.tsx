import { useEffect } from 'react';
import { Link, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { getRoleHome } from '@/features/auth/lib/role-routes';
import { AccountLoading } from '@/features/customer/components/AccountFeedback';
import { ServiceRequestWizard } from '@/features/service-requests/components/ServiceRequestWizard';
import { REQUEST_ROUTES } from '@/features/service-requests/request-routes';

/** Public: guests can describe their need; publishing requires a customer account. */
export function NewServiceRequestPage() {
  const { status, user } = useAuth();
  const [params, setParams] = useSearchParams();
  const category = params.get('category') ?? undefined;

  // The wizard has taken over the preselected service; a reload must not override later changes.
  useEffect(() => {
    if (status !== 'initializing' && params.has('category')) {
      setParams({}, { replace: true });
    }
  }, [status, params, setParams]);

  return (
    <section className="mx-auto grid max-w-3xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <PageHeader
        eyebrow="Miễn phí, không cần thanh toán trước"
        title="Đăng yêu cầu sửa chữa"
        description="Mô tả việc cần sửa trong vài bước ngắn. Thông tin của bạn được lưu nháp trong lúc điền."
        actions={
          user?.role === 'CUSTOMER' && (
            <Link to={REQUEST_ROUTES.list} className={buttonVariants({ variant: 'outline' })}>
              Yêu cầu của tôi
            </Link>
          )
        }
      />
      <Card>
        <CardContent>
          {status === 'initializing' ? (
            <AccountLoading>Đang tải…</AccountLoading>
          ) : user && user.role !== 'CUSTOMER' ? (
            <div className="grid justify-items-start gap-3">
              <p>Chỉ tài khoản khách hàng mới có thể đăng yêu cầu sửa chữa.</p>
              <Link to={getRoleHome(user)} className={buttonVariants({ variant: 'outline' })}>
                Vào tài khoản
              </Link>
            </div>
          ) : (
            <ServiceRequestWizard mode="create" initialCategoryId={category} />
          )}
        </CardContent>
      </Card>
    </section>
  );
}
