import { useMutation, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, AlertTriangle, Loader2, RotateCcw } from 'lucide-react';
import { Alert } from '@/components/ui/alert';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { getErrorMessage } from '@/features/auth/lib/error-messages';
import {
  verificationKeys,
  workerVerificationApi,
} from '@/features/worker-verification/api/worker-verification-api';
import {
  EKYC_ISSUE_LABEL,
  formatDate,
  formatDateTime,
} from '@/features/worker-verification/lib/labels';
import type {
  AdminApplicationDetail,
  EkycCheck,
} from '@/features/worker-verification/types/verification';

const OUTCOME = {
  PASS: { label: 'Đạt', variant: 'success' },
  REVIEW: { label: 'Cần xem lại', variant: 'warning' },
  FAIL: { label: 'Không đạt', variant: 'destructive' },
} as const;

const STATUS_TEXT: Record<Exclude<EkycCheck['status'], 'COMPLETED'>, string> = {
  QUEUED: 'Đang chờ kiểm tra. Trang này tự cập nhật khi có kết quả.',
  RUNNING: 'Đang kiểm tra. Trang này tự cập nhật khi có kết quả.',
  FAILED: 'Không kiểm tra tự động được. Bạn có thể chạy lại hoặc tự đối chiếu giấy tờ.',
  CANCELLED: 'Hồ sơ đã được quyết định trước khi kiểm tra xong.',
};

/** Result of the automated identity check. It advises; the administrator decides. */
export function EkycCard({ detail }: { detail: AdminApplicationDetail }) {
  const queryClient = useQueryClient();
  const { ekyc, application } = detail;
  const retry = useMutation({
    mutationFn: () => workerVerificationApi.retryEkyc(application.id),
    onSuccess: (updated) =>
      queryClient.setQueryData(verificationKeys.adminDetail(application.id), updated),
  });

  return (
    <Card>
      <CardHeader>
        <div className="flex flex-wrap items-center gap-3">
          <CardTitle as="h2" className="text-lg">
            Kiểm tra eKYC
          </CardTitle>
          {ekyc?.outcome && (
            <Badge variant={OUTCOME[ekyc.outcome].variant}>{OUTCOME[ekyc.outcome].label}</Badge>
          )}
        </div>
      </CardHeader>
      <CardContent className="grid gap-4 text-sm">
        {!ekyc && (
          <p className="text-muted-foreground">
            Hồ sơ này không có kiểm tra tự động. Hãy tự đối chiếu giấy tờ.
          </p>
        )}
        {ekyc?.simulated && (
          <Alert variant="warning">
            <AlertTriangle aria-hidden="true" />
            <p>Kết quả giả lập cho môi trường phát triển, không có giá trị xác minh.</p>
          </Alert>
        )}
        {ekyc && ekyc.status !== 'COMPLETED' && (
          <p className="text-muted-foreground">{STATUS_TEXT[ekyc.status]}</p>
        )}
        {retry.isError && (
          <Alert variant="destructive" role="alert">
            <AlertCircle aria-hidden="true" />
            <p>{getErrorMessage(retry.error)}</p>
          </Alert>
        )}
        {ekyc?.status === 'FAILED' && application.status === 'PENDING' && (
          <Button
            variant="outline"
            className="w-fit"
            onClick={() => retry.mutate()}
            disabled={retry.isPending}
          >
            {retry.isPending ? (
              <Loader2 className="animate-spin" aria-hidden="true" />
            ) : (
              <RotateCcw aria-hidden="true" />
            )}
            Chạy lại kiểm tra
          </Button>
        )}
        {ekyc?.status === 'COMPLETED' && (
          <>
            {ekyc.issues.length > 0 && (
              <ul className="grid list-disc gap-1 pl-5">
                {ekyc.issues.map((issue) => (
                  <li key={issue}>{EKYC_ISSUE_LABEL[issue]}</li>
                ))}
              </ul>
            )}
            <dl className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              <Item label="Họ tên trên CCCD" value={ekyc.fullName} />
              <Item
                label="Ngày sinh trên CCCD"
                value={ekyc.dateOfBirth && formatDate(ekyc.dateOfBirth)}
              />
              <Item label="Số CCCD" value={ekyc.idNumberLast4 && `•••• ${ekyc.idNumberLast4}`} />
              <Item label="Ngày hết hạn" value={ekyc.expiryDate && formatDate(ekyc.expiryDate)} />
              <Item
                label="Độ khớp khuôn mặt"
                value={
                  ekyc.faceSimilarity === undefined
                    ? undefined
                    : `${ekyc.faceSimilarity.toLocaleString('vi-VN')}%`
                }
              />
              <Item label="Kiểm tra lúc" value={formatDateTime(ekyc.completedAt)} />
            </dl>
          </>
        )}
      </CardContent>
    </Card>
  );
}

function Item({ label, value }: { label: string; value?: string }) {
  return (
    <div className="min-w-0">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="font-medium break-words">{value || '—'}</dd>
    </div>
  );
}
