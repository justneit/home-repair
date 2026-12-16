import { Lock } from 'lucide-react';
import { Link, useNavigate } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { ServiceRequestWizard } from '@/features/service-requests/components/ServiceRequestWizard';
import { REQUEST_ROUTES } from '@/features/service-requests/request-routes';
import { useServiceRequest } from '@/features/service-requests/api/use-service-request';
import {
  BackToRequests,
  RequestNotFound,
} from '@/features/service-requests/components/RequestPageParts';

export function EditServiceRequestPage() {
  const { query, notFound } = useServiceRequest();
  const navigate = useNavigate();
  const request = query.data;

  return (
    <section className="mx-auto grid max-w-3xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <BackToRequests />
      {notFound ? (
        <RequestNotFound />
      ) : query.isPending ? (
        <AccountLoading>Đang tải yêu cầu…</AccountLoading>
      ) : query.isError ? (
        <AccountFeedback error={query.error} retry={() => void query.refetch()} />
      ) : (
        request && (
          <>
            <PageHeader title="Chỉnh sửa yêu cầu" description={request.title} />
            {request.editable ? (
              <Card>
                <CardContent>
                  <ServiceRequestWizard
                    key={request.id}
                    mode="edit"
                    request={request}
                    onSaved={(saved) =>
                      void navigate(REQUEST_ROUTES.detail(saved.id), {
                        state: { message: 'Đã cập nhật yêu cầu.' },
                      })
                    }
                  />
                </CardContent>
              </Card>
            ) : (
              <Alert variant="warning">
                <Lock aria-hidden="true" />
                <div className="grid justify-items-start gap-2">
                  <p>
                    {request.status === 'OPEN' && request.activeQuotationCount > 0
                      ? 'Yêu cầu đã có báo giá nên không thể chỉnh sửa. Nếu cần thay đổi, hãy hủy và đăng yêu cầu mới.'
                      : 'Yêu cầu này không còn chỉnh sửa được.'}
                  </p>
                  <Link
                    to={REQUEST_ROUTES.detail(request.id)}
                    className={buttonVariants({ variant: 'outline' })}
                  >
                    Xem yêu cầu
                  </Link>
                </div>
              </Alert>
            )}
          </>
        )
      )}
    </section>
  );
}
