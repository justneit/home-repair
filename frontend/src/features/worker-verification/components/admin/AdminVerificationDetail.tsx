import { useQuery } from '@tanstack/react-query';
import { AlertCircle, ArrowLeft, Loader2 } from 'lucide-react';
import { Link, useLocation } from 'react-router';
import { Alert } from '@/components/ui/alert';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { getErrorMessage } from '@/features/auth/lib/error-messages';
import {
  verificationKeys,
  workerVerificationApi,
} from '@/features/worker-verification/api/worker-verification-api';
import { ApplicationDetails } from '@/features/worker-verification/components/ApplicationDetails';
import { DecisionPanel } from '@/features/worker-verification/components/admin/DecisionPanel';
import { EkycCard } from '@/features/worker-verification/components/admin/EkycCard';
import { VerificationHistory } from '@/features/worker-verification/components/VerificationHistory';
import { VerificationStatusBadge } from '@/features/worker-verification/components/VerificationStatusBadge';
import { formatDateTime } from '@/features/worker-verification/lib/labels';
import { cn } from '@/lib/utils';

const EKYC_REFRESH_MS = 5_000;

const ACCOUNT_STATUS_LABEL = {
  ACTIVE: 'Hoạt động',
  INACTIVE: 'Không hoạt động',
  SUSPENDED: 'Tạm khóa',
} as const;

export function AdminVerificationDetail({ applicationId }: { applicationId: number }) {
  const { search } = useLocation();
  const query = useQuery({
    queryKey: verificationKeys.adminDetail(applicationId),
    queryFn: () => workerVerificationApi.adminDetail(applicationId),
    refetchInterval: (current) => {
      const status = current.state.data?.ekyc?.status;
      return status === 'QUEUED' || status === 'RUNNING' ? EKYC_REFRESH_MS : false;
    },
  });

  const backLink = (
    <Link
      to={{ pathname: '/admin/worker-verifications', search }}
      className="inline-flex w-fit items-center gap-1.5 rounded-full text-sm font-semibold text-muted-foreground transition-colors outline-none hover:text-foreground focus-visible:ring-[3px] focus-visible:ring-ring/40"
    >
      <ArrowLeft className="size-4" aria-hidden="true" />
      Danh sách hồ sơ
    </Link>
  );

  if (query.isPending) {
    return (
      <div className="grid gap-6">
        {backLink}
        <p className="flex items-center gap-2 text-sm text-muted-foreground" role="status">
          <Loader2 className="size-4 animate-spin" aria-hidden="true" />
          Đang tải hồ sơ...
        </p>
      </div>
    );
  }
  if (query.isError) {
    return (
      <div className="grid gap-6">
        {backLink}
        <Alert variant="destructive" role="alert">
          <AlertCircle aria-hidden="true" />
          <p>{getErrorMessage(query.error)}</p>
        </Alert>
      </div>
    );
  }

  const detail = query.data;
  const { worker, application } = detail;

  return (
    <div className="grid gap-6">
      {backLink}
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-3xl font-bold sm:text-4xl">{application.fullName}</h1>
        <VerificationStatusBadge status={application.status} />
        {!detail.current && !detail.allowedActions.includes('REVOKE') && (
          <span className="text-sm text-muted-foreground">(hồ sơ cũ)</span>
        )}
      </div>

      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_22rem]">
        <div className="grid content-start gap-6">
          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Xét duyệt
              </CardTitle>
            </CardHeader>
            <CardContent className="grid gap-4">
              {(application.reviewedAt || application.revokedAt) && (
                <dl className="grid gap-3 text-sm sm:grid-cols-2">
                  {application.reviewedAt && (
                    <div>
                      <dt className="text-muted-foreground">Người xét duyệt</dt>
                      <dd className="font-medium">
                        {application.reviewedBy?.fullName ?? '—'} ·{' '}
                        {formatDateTime(application.reviewedAt)}
                      </dd>
                    </div>
                  )}
                  {application.revokedAt && (
                    <div>
                      <dt className="text-muted-foreground">Người thu hồi</dt>
                      <dd className="font-medium">
                        {application.revokedBy?.fullName ?? '—'} ·{' '}
                        {formatDateTime(application.revokedAt)}
                      </dd>
                    </div>
                  )}
                  {application.rejectionReason && (
                    <div className="sm:col-span-2">
                      <dt className="text-muted-foreground">Lý do từ chối</dt>
                      <dd className="break-words">{application.rejectionReason}</dd>
                    </div>
                  )}
                  {application.revocationReason && (
                    <div className="sm:col-span-2">
                      <dt className="text-muted-foreground">Lý do thu hồi</dt>
                      <dd className="break-words">{application.revocationReason}</dd>
                    </div>
                  )}
                </dl>
              )}
              <DecisionPanel detail={detail} />
            </CardContent>
          </Card>

          <EkycCard detail={detail} />

          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Hồ sơ đã gửi
              </CardTitle>
            </CardHeader>
            <CardContent>
              <ApplicationDetails
                application={application}
                loader={{ scope: 'admin', load: workerVerificationApi.getAdminDocument }}
              />
            </CardContent>
          </Card>
        </div>

        <aside className="grid content-start gap-6">
          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Tài khoản
              </CardTitle>
            </CardHeader>
            <CardContent>
              <dl className="grid gap-3 text-sm">
                <Row label="Họ và tên" value={worker.fullName} />
                <Row label="Email" value={worker.email} />
                <Row label="Số điện thoại" value={worker.phoneNumber} />
                <Row
                  label="Trạng thái tài khoản"
                  value={ACCOUNT_STATUS_LABEL[worker.accountStatus]}
                />
                <div>
                  <dt className="text-muted-foreground">Trạng thái xác minh</dt>
                  <dd className="mt-1">
                    <VerificationStatusBadge status={worker.verificationStatus} />
                  </dd>
                </div>
                <Row label="Đăng ký lúc" value={formatDateTime(worker.registeredAt)} />
              </dl>
            </CardContent>
          </Card>

          {detail.applications.length > 1 && (
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Các lần gửi hồ sơ
                </CardTitle>
              </CardHeader>
              <CardContent>
                <ul className="grid gap-2 text-sm">
                  {detail.applications.map((item) => (
                    <li key={item.id}>
                      <Link
                        to={{ pathname: `/admin/worker-verifications/${item.id}`, search }}
                        aria-current={item.id === application.id ? 'page' : undefined}
                        className={cn(
                          'flex items-center justify-between gap-2 rounded-xl border px-3 py-2 transition-colors outline-none hover:bg-accent focus-visible:ring-[3px] focus-visible:ring-ring/40',
                          item.id === application.id &&
                            'border-primary bg-highlight/20 hover:bg-highlight/30',
                        )}
                      >
                        <span>{formatDateTime(item.submittedAt)}</span>
                        <VerificationStatusBadge status={item.status} />
                      </Link>
                    </li>
                  ))}
                </ul>
              </CardContent>
            </Card>
          )}

          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Lịch sử xác minh
              </CardTitle>
            </CardHeader>
            <CardContent>
              <VerificationHistory events={detail.history} />
            </CardContent>
          </Card>
        </aside>
      </div>
    </div>
  );
}

function Row({ label, value }: { label: string; value: string }) {
  return (
    <div className="min-w-0">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="font-medium break-all">{value}</dd>
    </div>
  );
}
