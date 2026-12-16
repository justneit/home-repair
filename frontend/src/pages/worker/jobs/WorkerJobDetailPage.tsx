import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ArrowLeft, Ban, CheckCircle2, FileText, Lock, UserCheck } from 'lucide-react';
import type { ReactNode } from 'react';
import { Link, useNavigate, useParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { buttonVariants } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { getApiError } from '@/features/auth/lib/error-messages';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { jobsApi, quotationKeys } from '@/features/quotations/api/quotations-api';
import { CustomerContactCard } from '@/features/quotations/components/CustomerContactCard';
import { QuotationForm } from '@/features/quotations/components/QuotationForm';
import { QuotationStatusBadge } from '@/features/quotations/components/QuotationStatusBadge';
import { ISSUE_LABEL, formatMoney } from '@/features/quotations/lib/labels';
import { WORKER_ROUTES } from '@/features/quotations/worker-routes';
import type { EligibilityIssue, MyQuotation, QuotationPayload } from '@/features/quotations/types';
import { ProtectedAttachment } from '@/features/service-requests/components/ProtectedAttachment';
import { RequestStatusBadge } from '@/features/service-requests/components/RequestStatusBadge';
import { formatDateTime, scheduleLabel } from '@/features/service-requests/lib/labels';

export function WorkerJobDetailPage() {
  const id = Number(useParams().id);
  const valid = Number.isSafeInteger(id) && id > 0;
  const navigate = useNavigate();
  const client = useQueryClient();
  const job = useQuery({
    queryKey: quotationKeys.job(id),
    queryFn: () => jobsApi.get(id),
    enabled: valid,
  });
  const submit = useMutation({
    mutationFn: (payload: QuotationPayload) => jobsApi.submit(id, payload),
    async onSuccess(created) {
      client.setQueryData(quotationKeys.mineDetail(created.id), created);
      await Promise.all([
        client.invalidateQueries({ queryKey: quotationKeys.jobs, refetchType: 'none' }),
        client.invalidateQueries({ queryKey: quotationKeys.mine, refetchType: 'none' }),
      ]);
      void navigate(WORKER_ROUTES.quotation(created.id), {
        state: { message: 'Đã gửi báo giá. Khách hàng sẽ xem và phản hồi.' },
      });
    },
  });
  const notFound = !valid || getApiError(job.error)?.code === 'NOT_FOUND';
  const data = job.data;

  return (
    <section className="mx-auto grid w-full max-w-6xl gap-6 px-4 py-8 sm:px-6 sm:py-12">
      <Link
        to={WORKER_ROUTES.jobs}
        className={buttonVariants({ variant: 'ghost', size: 'sm', className: '-ml-2 w-fit' })}
      >
        <ArrowLeft aria-hidden="true" /> Tìm việc
      </Link>
      {notFound ? (
        <Card>
          <CardContent className="grid justify-items-start gap-3">
            <h1 className="text-2xl font-bold">Không tìm thấy yêu cầu</h1>
            <p className="text-muted-foreground">
              Yêu cầu không tồn tại, đã đóng hoặc không thuộc dịch vụ và khu vực của bạn.
            </p>
            <Link to={WORKER_ROUTES.jobs} className={buttonVariants({ variant: 'outline' })}>
              Xem việc phù hợp
            </Link>
          </CardContent>
        </Card>
      ) : job.isPending ? (
        <AccountLoading>Đang tải yêu cầu…</AccountLoading>
      ) : job.isError ? (
        <AccountFeedback error={job.error} retry={() => void job.refetch()} />
      ) : (
        data && (
          <>
            <PageHeader
              eyebrow={data.category.name}
              title={<span className="wrap-anywhere">{data.title}</span>}
              description={`Đăng lúc ${formatDateTime(data.createdAt)}`}
              actions={<RequestStatusBadge status={data.status} />}
            />
            {data.assignedToMe ? (
              <Alert variant="success">
                <UserCheck aria-hidden="true" />
                <p>Khách hàng đã chọn bạn cho yêu cầu này.</p>
              </Alert>
            ) : (
              <Alert>
                <Lock aria-hidden="true" />
                <p>
                  Để bảo vệ khách hàng, tên, số điện thoại và địa chỉ chính xác chỉ hiển thị khi bạn
                  được chọn.
                </p>
              </Alert>
            )}

            <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
              <div className="grid min-w-0 gap-6">
                <Card>
                  <CardHeader>
                    <CardTitle as="h2" className="text-lg">
                      Mô tả vấn đề
                    </CardTitle>
                  </CardHeader>
                  <CardContent>
                    <p className="wrap-anywhere whitespace-pre-line">{data.description}</p>
                  </CardContent>
                </Card>
                <Card>
                  <CardHeader>
                    <CardTitle as="h2" className="text-lg">
                      Ảnh và video
                    </CardTitle>
                  </CardHeader>
                  <CardContent className="grid gap-3">
                    {data.attachments.length > 0 ? (
                      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
                        {data.attachments.map((attachment) => (
                          <ProtectedAttachment
                            key={attachment.id}
                            requestId={data.id}
                            attachment={attachment}
                            source={{
                              queryKey: quotationKeys.jobAttachment(data.id, attachment.id),
                              load: () => jobsApi.attachment(data.id, attachment.id),
                            }}
                          />
                        ))}
                      </div>
                    ) : (
                      <p className="text-sm text-muted-foreground">Không có ảnh đính kèm.</p>
                    )}
                    {data.hiddenVideoCount > 0 && (
                      <p className="text-sm text-muted-foreground">
                        Khách hàng có đính kèm {data.hiddenVideoCount} video. Video chỉ hiển thị khi
                        bạn được chọn vì có thể chứa thông tin vị trí.
                      </p>
                    )}
                  </CardContent>
                </Card>
                {data.canQuote && (
                  <Card>
                    <CardHeader>
                      <CardTitle as="h2" className="text-lg">
                        Gửi báo giá
                      </CardTitle>
                    </CardHeader>
                    <CardContent>
                      <QuotationForm
                        submitLabel="Gửi báo giá"
                        pendingLabel="Đang gửi…"
                        pending={submit.isPending}
                        error={submit.error}
                        onSubmit={(payload) => submit.mutateAsync(payload).catch(() => undefined)}
                      />
                    </CardContent>
                  </Card>
                )}
              </div>

              <div className="grid min-w-0 gap-6">
                <Card>
                  <CardHeader>
                    <CardTitle as="h2" className="text-lg">
                      Thông tin yêu cầu
                    </CardTitle>
                  </CardHeader>
                  <CardContent>
                    <dl className="grid gap-4 text-sm">
                      <Detail label="Khu vực">
                        {data.wardName}, {data.provinceName}
                      </Detail>
                      <Detail label="Thời gian mong muốn">{scheduleLabel(data.schedule)}</Detail>
                      <Detail label="Ngân sách tham khảo">
                        {data.estimatedBudget ? formatMoney(data.estimatedBudget) : 'Chưa đặt'}
                      </Detail>
                      <Detail label="Báo giá đang chờ">
                        {data.quotationCount === 0
                          ? 'Chưa có báo giá'
                          : `${data.quotationCount} báo giá`}
                      </Detail>
                    </dl>
                  </CardContent>
                </Card>
                {data.customerContact && <CustomerContactCard contact={data.customerContact} />}
                <QuotationPanel
                  myQuotation={data.myQuotation}
                  blocked={data.quoteBlockedReason}
                  canQuote={data.canQuote}
                />
              </div>
            </div>
          </>
        )
      )}
    </section>
  );
}

function QuotationPanel({
  myQuotation,
  blocked,
  canQuote,
}: {
  myQuotation: MyQuotation | null;
  blocked: EligibilityIssue | null;
  canQuote: boolean;
}) {
  if (myQuotation && (myQuotation.status === 'SUBMITTED' || myQuotation.status === 'ACCEPTED')) {
    return (
      <Card>
        <CardHeader>
          <CardTitle as="h2" className="text-lg">
            Báo giá của bạn
          </CardTitle>
        </CardHeader>
        <CardContent className="grid justify-items-start gap-3 text-sm">
          <QuotationStatusBadge status={myQuotation.status} />
          <p>
            Tổng ước tính{' '}
            <span className="font-bold">{formatMoney(myQuotation.estimatedTotal)}</span>
          </p>
          <Link
            to={WORKER_ROUTES.quotation(myQuotation.id)}
            className={buttonVariants({ variant: 'outline' })}
          >
            {myQuotation.status === 'SUBMITTED' ? (
              <FileText aria-hidden="true" />
            ) : (
              <CheckCircle2 aria-hidden="true" />
            )}
            {myQuotation.status === 'SUBMITTED' ? 'Xem, sửa hoặc rút' : 'Xem báo giá'}
          </Link>
        </CardContent>
      </Card>
    );
  }
  if (canQuote || !blocked) return null;
  return (
    <Alert variant={blocked === 'UNAVAILABLE' ? 'warning' : 'default'}>
      <Ban aria-hidden="true" />
      <div className="grid justify-items-start gap-2">
        <p>{ISSUE_LABEL[blocked]}</p>
        {myQuotation && (
          <Link
            to={WORKER_ROUTES.quotation(myQuotation.id)}
            className="font-semibold underline-offset-4 hover:underline"
          >
            Xem báo giá trước đây
          </Link>
        )}
        {blocked === 'UNAVAILABLE' && (
          <Link to="/worker/profile" className={buttonVariants({ variant: 'outline', size: 'sm' })}>
            Bật nhận việc
          </Link>
        )}
      </div>
    </Alert>
  );
}

function Detail({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="grid gap-0.5">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="wrap-anywhere">{children}</dd>
    </div>
  );
}
