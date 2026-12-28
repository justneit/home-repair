import { useMutation, useQueryClient } from '@tanstack/react-query';
import { AlertCircle, CheckCircle2, Loader2, ShieldOff, XCircle } from 'lucide-react';
import { useState } from 'react';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { getApiError, getErrorMessage } from '@/features/auth/lib/error-messages';
import {
  verificationKeys,
  workerVerificationApi,
} from '@/features/worker-verification/api/worker-verification-api';
import type { AdminApplicationDetail } from '@/features/worker-verification/types/verification';

type Decision = 'APPROVE' | 'REJECT' | 'REVOKE';

const SUCCESS: Record<Decision, string> = {
  APPROVE: 'Đã duyệt hồ sơ. Thợ có thể bắt đầu cung cấp dịch vụ.',
  REJECT: 'Đã từ chối hồ sơ. Thợ sẽ thấy lý do và có thể gửi lại.',
  REVOKE: 'Đã thu hồi xác minh. Thợ không thể cung cấp dịch vụ cho đến khi được duyệt lại.',
};

/** Approve / reject / revoke with an explicit confirmation step; reasons are mandatory. */
export function DecisionPanel({ detail }: { detail: AdminApplicationDetail }) {
  const queryClient = useQueryClient();
  const [pending, setPending] = useState<Decision | null>(null);
  const [reason, setReason] = useState('');
  const [reasonError, setReasonError] = useState<string>();
  const [done, setDone] = useState<Decision | null>(null);
  const applicationId = detail.application.id;
  // Without a check (disabled, or an older application) approval works as before.
  const ekycNotPassed = Boolean(detail.ekyc) && detail.ekyc?.outcome !== 'PASS';
  const needsReason = pending !== 'APPROVE' || ekycNotPassed;

  const mutation = useMutation({
    mutationFn: (decision: Decision) => {
      if (decision === 'APPROVE') {
        return workerVerificationApi.approve(applicationId, reason.trim() || undefined);
      }
      if (decision === 'REJECT') return workerVerificationApi.reject(applicationId, reason.trim());
      return workerVerificationApi.revoke(applicationId, reason.trim());
    },
    onSuccess: (updated, decision) => {
      queryClient.setQueryData(verificationKeys.adminDetail(applicationId), updated);
      queryClient.invalidateQueries({ queryKey: [...verificationKeys.adminAll, 'list'] });
      setDone(decision);
      setPending(null);
      setReason('');
    },
    onError: (error) => {
      if (getApiError(error)?.code === 'VERIFICATION_STATUS_CONFLICT') {
        queryClient.invalidateQueries({ queryKey: verificationKeys.adminDetail(applicationId) });
      }
    },
  });

  const start = (decision: Decision) => {
    setPending(decision);
    setReason('');
    setReasonError(undefined);
    setDone(null);
    mutation.reset();
  };

  const confirm = () => {
    if (needsReason) {
      const trimmed = reason.trim();
      if (trimmed.length < 5) {
        setReasonError('Vui lòng nhập lý do (ít nhất 5 ký tự)');
        return;
      }
    }
    mutation.mutate(pending!);
  };

  const allowed = detail.allowedActions;

  return (
    <div className="grid gap-4">
      {done && (
        <Alert variant="success" role="status">
          <CheckCircle2 aria-hidden="true" />
          <p>{SUCCESS[done]}</p>
        </Alert>
      )}
      {mutation.isError && (
        <Alert variant="destructive" role="alert">
          <AlertCircle aria-hidden="true" />
          <p>{getErrorMessage(mutation.error)}</p>
        </Alert>
      )}

      {allowed.length === 0 && !done && (
        <p className="text-sm text-muted-foreground">
          {detail.current
            ? 'Không có thao tác nào cho trạng thái hiện tại.'
            : 'Đây là hồ sơ cũ; chỉ hồ sơ mới nhất của thợ mới được xét duyệt.'}
        </p>
      )}

      {pending === null ? (
        <div className="flex flex-wrap gap-3">
          {allowed.includes('APPROVE') && (
            <Button onClick={() => start('APPROVE')}>
              <CheckCircle2 aria-hidden="true" />
              Duyệt hồ sơ
            </Button>
          )}
          {allowed.includes('REJECT') && (
            <Button variant="outline" onClick={() => start('REJECT')}>
              <XCircle aria-hidden="true" />
              Từ chối
            </Button>
          )}
          {allowed.includes('REVOKE') && (
            <Button variant="outline" onClick={() => start('REVOKE')}>
              <ShieldOff aria-hidden="true" />
              Thu hồi xác minh
            </Button>
          )}
        </div>
      ) : (
        <div className="grid gap-4 rounded-xl border bg-background/60 p-4">
          {pending === 'APPROVE' && (
            <p className="text-sm">
              Xác nhận duyệt hồ sơ của <strong>{detail.application.fullName}</strong>? Hãy chắc chắn
              rằng thông tin và giấy tờ trùng khớp.
            </p>
          )}
          {needsReason && (
            <div className="grid gap-2">
              <Label htmlFor="decision-reason">
                {pending === 'APPROVE'
                  ? 'Lý do duyệt dù eKYC chưa đạt (bắt buộc, chỉ quản trị viên thấy)'
                  : `${pending === 'REJECT' ? 'Lý do từ chối' : 'Lý do thu hồi'} (bắt buộc, thợ sẽ thấy lý do này)`}
              </Label>
              <Textarea
                id="decision-reason"
                value={reason}
                maxLength={1000}
                rows={4}
                aria-invalid={reasonError ? true : undefined}
                aria-describedby={reasonError ? 'decision-reason-error' : undefined}
                onChange={(event) => {
                  setReason(event.target.value);
                  setReasonError(undefined);
                }}
                placeholder={
                  pending === 'APPROVE'
                    ? 'Ví dụ: Đã gọi video và đối chiếu CCCD gốc.'
                    : 'Ví dụ: Ảnh CCCD mặt trước bị mờ, vui lòng chụp lại.'
                }
              />
              {reasonError && (
                <p id="decision-reason-error" className="text-sm text-destructive">
                  {reasonError}
                </p>
              )}
            </div>
          )}
          <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
            <Button
              variant="outline"
              onClick={() => setPending(null)}
              disabled={mutation.isPending}
            >
              Hủy
            </Button>
            <Button onClick={confirm} disabled={mutation.isPending}>
              {mutation.isPending && <Loader2 className="animate-spin" aria-hidden="true" />}
              {pending === 'APPROVE'
                ? 'Xác nhận duyệt'
                : pending === 'REJECT'
                  ? 'Xác nhận từ chối'
                  : 'Xác nhận thu hồi'}
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}
