import { useMutation, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import { quotationKeys, workerQuotationsApi } from '@/features/quotations/api/quotations-api';
import type { WorkerQuotationDetail } from '@/features/quotations/types';

/** Withdraws an active quotation with an optional reason; the history is kept. */
export function WithdrawQuotationDialog({
  quotation,
  onClose,
  onWithdrawn,
}: {
  quotation: WorkerQuotationDetail;
  onClose: () => void;
  onWithdrawn: () => void;
}) {
  const client = useQueryClient();
  const [reason, setReason] = useState('');
  const withdraw = useMutation({
    mutationFn: () => workerQuotationsApi.withdraw(quotation.id, reason.trim()),
    async onSuccess(updated) {
      client.setQueryData(quotationKeys.mineDetail(updated.id), updated);
      await Promise.all([
        client.invalidateQueries({ queryKey: quotationKeys.mine, refetchType: 'none' }),
        client.invalidateQueries({ queryKey: quotationKeys.jobs }),
      ]);
      onWithdrawn();
    },
  });

  return (
    <ConfirmDialog
      title="Rút báo giá này?"
      detail="Khách hàng sẽ không còn thấy báo giá. Bạn có thể gửi báo giá mới khi yêu cầu vẫn đang mở."
      action="Rút báo giá"
      pendingLabel="Đang rút…"
      cancelLabel="Quay lại"
      pending={withdraw.isPending}
      error={withdraw.error}
      onCancel={onClose}
      onConfirm={() => {
        if (!withdraw.isPending) withdraw.mutate();
      }}
    >
      <div className="grid gap-2">
        <Label htmlFor="withdraw-reason">Lý do (không bắt buộc)</Label>
        <Textarea
          id="withdraw-reason"
          rows={3}
          maxLength={500}
          value={reason}
          onChange={(event) => setReason(event.target.value)}
        />
      </div>
    </ConfirmDialog>
  );
}
