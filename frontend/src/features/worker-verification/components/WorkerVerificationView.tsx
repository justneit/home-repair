import { useQuery, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, ArrowRight, CheckCircle2, Loader2, Pencil } from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { Alert } from '@/components/ui/alert';
import { Button, buttonVariants } from '@/components/ui/button';
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui/card';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { getErrorMessage } from '@/features/auth/lib/error-messages';
import { authStore } from '@/features/auth/session/auth-store';
import {
  verificationKeys,
  workerVerificationApi,
} from '@/features/worker-verification/api/worker-verification-api';
import { ApplicationDetails } from '@/features/worker-verification/components/ApplicationDetails';
import { ResubmitApplicationForm } from '@/features/worker-verification/components/ResubmitApplicationForm';
import { VerificationHistory } from '@/features/worker-verification/components/VerificationHistory';
import { VerificationStatusBadge } from '@/features/worker-verification/components/VerificationStatusBadge';
import { formatDateTime } from '@/features/worker-verification/lib/labels';
import type {
  VerificationStatus,
  WorkerVerificationOverview,
} from '@/features/worker-verification/types/verification';

const COPY: Record<VerificationStatus, { title: string; description: string }> = {
  UNVERIFIED: {
    title: 'Bạn chưa gửi hồ sơ xác minh',
    description:
      'Hoàn thành hồ sơ dưới đây. Sau khi được quản trị viên duyệt, bạn có thể bắt đầu cung cấp dịch vụ.',
  },
  PENDING: {
    title: 'Hồ sơ đang chờ duyệt',
    description: 'Quản trị viên đang kiểm tra hồ sơ của bạn. Trang này tự cập nhật khi có kết quả.',
  },
  APPROVED: {
    title: 'Hồ sơ đã được duyệt',
    description: 'Bạn đã được xác minh và có thể sử dụng các chức năng dành cho thợ.',
  },
  REJECTED: {
    title: 'Hồ sơ bị từ chối',
    description: 'Vui lòng xem lý do, chỉnh sửa thông tin và gửi lại hồ sơ.',
  },
  REVOKED: {
    title: 'Xác minh đã bị thu hồi',
    description:
      'Bạn tạm thời không thể cung cấp dịch vụ. Bạn có thể cập nhật và gửi lại hồ sơ để được xem xét.',
  },
};

const PENDING_REFRESH_MS = 30_000;

/** The worker's verification page: status, reason, submitted data, (re)submission and history. */
export function WorkerVerificationView() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [params, setParams] = useSearchParams();
  const editing = params.get('edit') === '1';
  const setEditing = (enabled: boolean) => {
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        if (enabled) next.set('edit', '1');
        else next.delete('edit');
        return next;
      },
      { replace: true },
    );
  };
  const [justSubmitted, setJustSubmitted] = useState(false);
  const query = useQuery({
    queryKey: verificationKeys.mine,
    queryFn: workerVerificationApi.getMine,
    refetchInterval: (current) =>
      current.state.data?.currentApplication?.status === 'PENDING' ? PENDING_REFRESH_MS : false,
  });
  const status = query.data?.status;

  // Keep the session's copy of the status current, so route guards follow approvals/revocations.
  useEffect(() => {
    if (user && status && user.workerVerificationStatus !== status) {
      authStore.updateUser({ ...user, workerVerificationStatus: status });
    }
  }, [user, status]);

  if (query.isPending) {
    return (
      <div className="grid place-items-center py-20" role="status">
        <Loader2 className="size-8 animate-spin text-primary" aria-hidden="true" />
        <span className="sr-only">Đang tải hồ sơ xác minh...</span>
      </div>
    );
  }
  if (query.isError) {
    return (
      <Alert variant="destructive" role="alert">
        <AlertCircle aria-hidden="true" />
        <div className="grid gap-2">
          <p>{getErrorMessage(query.error)}</p>
          <Button size="sm" variant="outline" onClick={() => query.refetch()}>
            Thử lại
          </Button>
        </div>
      </Alert>
    );
  }

  const overview = query.data;
  const application = overview.currentApplication;
  const latestStatus = application?.status ?? overview.status;
  const copy = COPY[latestStatus];
  const updatingApproved = overview.status === 'APPROVED' && latestStatus !== 'APPROVED';
  const reason =
    latestStatus === 'REJECTED'
      ? application?.rejectionReason
      : latestStatus === 'REVOKED'
        ? application?.revocationReason
        : undefined;
  const showForm = overview.canSubmit && (editing || application === null);

  const handleSubmitted = (next: WorkerVerificationOverview) => {
    queryClient.setQueryData(verificationKeys.mine, next);
    setEditing(false);
    setJustSubmitted(true);
    window.scrollTo?.({ top: 0, behavior: 'smooth' });
  };

  return (
    <div className="grid gap-6">
      <Card>
        <CardHeader>
          <div className="flex flex-wrap items-center gap-3">
            <CardTitle as="h2" className="text-xl">
              {copy.title}
            </CardTitle>
            <VerificationStatusBadge status={latestStatus} />
          </div>
          <CardDescription>
            {updatingApproved
              ? 'Hồ sơ đã duyệt vẫn có hiệu lực. Thông tin trong lần gửi mới sẽ được áp dụng sau khi duyệt.'
              : copy.description}
          </CardDescription>
        </CardHeader>
        <CardContent className="grid gap-4">
          {overview.status === 'REVOKED' && latestStatus !== 'REVOKED' && (
            <Alert variant="warning">
              <AlertCircle aria-hidden="true" />
              <p>Xác minh trước đó đã bị thu hồi. Xem lý do trong lịch sử xác minh.</p>
            </Alert>
          )}
          {justSubmitted && latestStatus === 'PENDING' && (
            <Alert variant="success" role="status">
              <CheckCircle2 aria-hidden="true" />
              <p>Đã gửi hồ sơ thành công. Chúng tôi sẽ thông báo kết quả tại trang này.</p>
            </Alert>
          )}
          {latestStatus === 'PENDING' && overview.identityCheckRunning && (
            <p className="text-sm text-muted-foreground">
              Hệ thống đang kiểm tra giấy tờ và ảnh khuôn mặt của bạn trước khi quản trị viên xem
              xét.
            </p>
          )}
          {reason && (
            <Alert variant="destructive">
              <AlertCircle aria-hidden="true" />
              <div>
                <p className="font-medium">Lý do</p>
                <p className="break-words">{reason}</p>
              </div>
            </Alert>
          )}
          {application && (
            <p className="text-sm text-muted-foreground">
              Gửi lúc {formatDateTime(application.submittedAt)}
              {application.reviewedAt &&
                ` · Xét duyệt lúc ${formatDateTime(application.reviewedAt)}`}
            </p>
          )}
          <div className="flex flex-wrap gap-3">
            {overview.status === 'APPROVED' && (
              <Link to="/worker" className={buttonVariants()}>
                Vào trang dành cho thợ
                <ArrowRight aria-hidden="true" />
              </Link>
            )}
            {overview.canSubmit && application && !editing && (
              <Button onClick={() => setEditing(true)}>
                <Pencil aria-hidden="true" />
                {overview.status === 'APPROVED'
                  ? 'Cập nhật thông tin xác minh'
                  : 'Chỉnh sửa và gửi lại hồ sơ'}
              </Button>
            )}
          </div>
        </CardContent>
      </Card>

      {showForm ? (
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-xl">
              {application ? 'Cập nhật hồ sơ xác minh' : 'Hồ sơ xác minh'}
            </CardTitle>
          </CardHeader>
          <CardContent>
            <ResubmitApplicationForm
              revision={overview.status === 'APPROVED'}
              fullName={overview.fullName}
              previous={application}
              onSubmitted={handleSubmitted}
              onCancel={application ? () => setEditing(false) : undefined}
            />
          </CardContent>
        </Card>
      ) : (
        application && (
          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-xl">
                Hồ sơ đã gửi
              </CardTitle>
            </CardHeader>
            <CardContent>
              <ApplicationDetails
                application={application}
                loader={{ scope: 'mine', load: workerVerificationApi.getMyDocument }}
              />
            </CardContent>
          </Card>
        )
      )}

      <Card>
        <CardHeader>
          <CardTitle as="h2" className="text-xl">
            Lịch sử xác minh
          </CardTitle>
        </CardHeader>
        <CardContent>
          <VerificationHistory events={overview.history} />
        </CardContent>
      </Card>
    </div>
  );
}
