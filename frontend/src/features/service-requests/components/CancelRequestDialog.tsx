import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import {
  serviceRequestKeys,
  serviceRequestsApi,
} from '@/features/service-requests/api/service-requests-api';
import type { ServiceRequestDetail } from '@/features/service-requests/types';
import { cn } from '@/lib/utils';

const QUICK_REASONS = [
  'Tôi đã tự sửa được',
  'Không còn nhu cầu sửa chữa',
  'Muốn thay đổi và đăng yêu cầu mới',
];

/** Cancels with a required reason. The request and its history are kept. */
export function CancelRequestDialog({
  request,
  onClose,
  onCancelled,
}: {
  request: ServiceRequestDetail;
  onClose: () => void;
  onCancelled: () => void;
}) {
  const client = useQueryClient();
  const [reason, setReason] = useState('');
  const [error, setError] = useState('');
  const cancel = useMutation({
    mutationFn: (text: string) => serviceRequestsApi.cancel(request.id, text),
    async onSuccess(updated) {
      client.setQueryData(serviceRequestKeys.detail(updated.id), updated);
      await client.invalidateQueries({ queryKey: serviceRequestKeys.all, refetchType: 'none' });
      onCancelled();
    },
  });

  return (
    <ConfirmDialog
      title="Hủy yêu cầu này?"
      detail={`Yêu cầu sẽ chuyển sang trạng thái Đã hủy và không thể chỉnh sửa.${
        request.activeQuotationCount > 0
          ? ` ${request.activeQuotationCount} báo giá đang chờ sẽ được đóng.`
          : ''
      } Lịch sử yêu cầu vẫn được giữ lại.`}
      action="Hủy yêu cầu"
      pendingLabel="Đang hủy…"
      cancelLabel="Quay lại"
      pending={cancel.isPending}
      error={cancel.error}
      onCancel={onClose}
      onConfirm={() => {
        const text = reason.trim();
        if (text.length < 5) {
          setError('Vui lòng cho biết lý do hủy (ít nhất 5 ký tự).');
          return;
        }
        if (!cancel.isPending) cancel.mutate(text);
      }}
    >
      <div className="grid gap-2">
        <Label htmlFor="cancel-reason">Lý do hủy</Label>
        <div className="flex flex-wrap gap-2">
          {QUICK_REASONS.map((quick) => (
            <button
              key={quick}
              type="button"
              aria-pressed={reason === quick}
              onClick={() => {
                setReason(quick);
                setError('');
              }}
              className={cn(
                'min-h-9 rounded-full border px-3 text-xs font-semibold outline-none hover:border-primary/40 focus-visible:ring-[3px] focus-visible:ring-ring/40',
                reason === quick
                  ? 'border-primary bg-highlight text-highlight-foreground'
                  : 'bg-card',
              )}
            >
              {quick}
            </button>
          ))}
        </div>
        <Textarea
          id="cancel-reason"
          rows={3}
          maxLength={500}
          value={reason}
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? 'cancel-reason-error' : undefined}
          placeholder="Hoặc nhập lý do của bạn"
          onChange={(event) => {
            setReason(event.target.value);
            setError('');
          }}
        />
        {error && (
          <p id="cancel-reason-error" className="text-sm text-destructive">
            {error}
          </p>
        )}
      </div>
    </ConfirmDialog>
  );
}
