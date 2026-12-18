import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Info } from 'lucide-react';
import { useId, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Label } from '@/components/ui/label';
import { Textarea } from '@/components/ui/textarea';
import { PrivateImage, QueryState, StatusBadge } from '@/features/admin/components/AdminBits';
import {
  DISPUTE_CATEGORY,
  DISPUTE_OUTCOME,
  DISPUTE_STATUS,
  ENTRY_KIND,
  label,
  ROLE_LABEL,
  toneOf,
} from '@/features/admin/labels';
import { disputeKeys, disputesApi, type DisputeView, type Side } from '@/features/disputes/api';
import { ErrorText, ReasonForm } from '@/features/finance/components/FinanceBits';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { EvidencePicker } from './EvidencePicker';

export function DisputeDetailPage({ side }: { side: Side }) {
  const id = Number(useParams().id);
  const client = useQueryClient();
  const detail = useQuery({
    queryKey: disputeKeys.detail(side, id),
    queryFn: () => disputesApi.get(side, id),
  });
  const update = (data: DisputeView) => {
    client.setQueryData(disputeKeys.detail(side, id), data);
    void client.invalidateQueries({ queryKey: disputeKeys.all });
  };
  const [withdrawing, setWithdrawing] = useState(false);
  const withdraw = useMutation({
    mutationFn: (reason: string) =>
      disputesApi.withdraw(side, id, reason, detail.data?.revision ?? 0),
    onSuccess: (data) => {
      update(data);
      setWithdrawing(false);
    },
  });
  const data = detail.data;
  const bookingPath =
    side === 'customer'
      ? `/customer/requests/${data?.summary.requestId}`
      : `/worker/bookings/${data?.summary.bookingId}`;

  return (
    <div className="grid gap-6">
      <Link to={`/${side}/disputes`} className="w-fit text-sm text-primary hover:underline">
        ← Khiếu nại của tôi
      </Link>
      <QueryState query={detail} label="khiếu nại" />
      {data && (
        <>
          <PageHeader
            eyebrow={`Khiếu nại #${data.summary.id} · lịch #${data.summary.bookingId}`}
            title={DISPUTE_CATEGORY[data.summary.category] ?? data.summary.category}
            description={data.summary.title}
            actions={
              <StatusBadge
                label={label(DISPUTE_STATUS, data.summary.status)}
                tone={toneOf(DISPUTE_STATUS, data.summary.status)}
              />
            }
          />
          {data.summary.evidenceRequestedFromMe && (
            <Alert variant="warning">
              <Info aria-hidden="true" />
              <p>
                Quản trị viên cần bạn bổ sung thông tin
                {data.summary.evidenceDueAt
                  ? ` trước ${formatDateTime(data.summary.evidenceDueAt)}`
                  : ''}
                . Xem yêu cầu bên dưới và gửi trình bày kèm ảnh.
              </p>
            </Alert>
          )}
          {(data.serviceSuspended || data.paymentHeld) && data.summary.status !== 'CLOSED' && (
            <Alert variant="info">
              <Info aria-hidden="true" />
              <p>
                {data.serviceSuspended ? 'Dịch vụ đang tạm dừng trong khi chờ xử lý. ' : ''}
                {data.paymentHeld
                  ? 'Khoản thanh toán liên quan đang được giữ cho đến khi có kết luận.'
                  : ''}
              </p>
            </Alert>
          )}
          {data.resolutionSummary && (
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Kết quả xử lý: {label(DISPUTE_OUTCOME, data.summary.outcome)}
                </CardTitle>
              </CardHeader>
              <CardContent className="text-sm whitespace-pre-line">
                {data.resolutionSummary}
              </CardContent>
            </Card>
          )}
          <Card>
            <CardHeader>
              <CardTitle as="h2" className="text-lg">
                Diễn biến
              </CardTitle>
            </CardHeader>
            <CardContent>
              <ol className="grid gap-3">
                {data.entries.map((entry) => (
                  <li key={entry.id} className="grid gap-1.5 rounded-xl border p-3 text-sm">
                    <span className="flex flex-wrap justify-between gap-2">
                      <span className="font-semibold">
                        {ENTRY_KIND[entry.kind] ?? entry.kind} ·{' '}
                        {entry.mine ? 'Bạn' : (ROLE_LABEL[entry.authorRole] ?? entry.authorRole)}
                      </span>
                      <span className="text-xs text-muted-foreground">
                        {formatDateTime(entry.createdAt)}
                      </span>
                    </span>
                    {entry.kind === 'STATUS_CHANGE' && (
                      <span className="text-muted-foreground">
                        {label(DISPUTE_STATUS, entry.fromStatus)} →{' '}
                        {label(DISPUTE_STATUS, entry.toStatus)}
                      </span>
                    )}
                    {entry.body && <p className="whitespace-pre-line">{entry.body}</p>}
                    {entry.attachments.length > 0 && (
                      <ul className="flex flex-wrap gap-3">
                        {entry.attachments.map((file) => (
                          <li key={file.id}>
                            <PrivateImage
                              url={disputesApi.file(side, id, file.id)}
                              alt="Ảnh bằng chứng"
                            />
                          </li>
                        ))}
                      </ul>
                    )}
                  </li>
                ))}
              </ol>
              <p className="mt-3 text-xs text-muted-foreground">
                Trình bày của bạn chỉ bạn và quản trị viên xem được; bên kia không thấy nội dung
                này.
              </p>
            </CardContent>
          </Card>
          {data.canAddStatement && <StatementForm side={side} id={id} onDone={update} />}
          <div className="flex flex-wrap gap-2">
            <Link to={bookingPath} className="text-sm text-primary hover:underline">
              Xem lịch hẹn liên quan
            </Link>
          </div>
          {data.canWithdraw &&
            (withdrawing ? (
              <ReasonForm
                label="Lý do rút khiếu nại"
                submitLabel="Xác nhận rút khiếu nại"
                variant="outline"
                min={5}
                pending={withdraw.isPending}
                error={withdraw.error}
                onCancel={() => setWithdrawing(false)}
                onSubmit={(reason) => withdraw.mutate(reason)}
              />
            ) : (
              <Button
                variant="ghost"
                className="justify-self-start"
                onClick={() => setWithdrawing(true)}
              >
                Rút khiếu nại
              </Button>
            ))}
        </>
      )}
    </div>
  );
}

function StatementForm({
  side,
  id,
  onDone,
}: {
  side: Side;
  id: number;
  onDone: (data: DisputeView) => void;
}) {
  const textId = useId();
  const [body, setBody] = useState('');
  const [files, setFiles] = useState<File[]>([]);
  const [formKey, setFormKey] = useState(0);
  const mutation = useMutation({
    mutationFn: () => disputesApi.statement(side, id, body.trim(), files),
    onSuccess: (data) => {
      onDone(data);
      setBody('');
      setFiles([]);
      setFormKey((key) => key + 1);
    },
  });
  function submit(event: FormEvent) {
    event.preventDefault();
    if (body.trim().length >= 5) mutation.mutate();
  }
  return (
    <form key={formKey} onSubmit={submit} className="grid gap-3 rounded-2xl border bg-card p-4">
      <h2 className="text-lg font-bold">Bổ sung trình bày</h2>
      <div className="grid gap-1.5">
        <Label htmlFor={textId}>Nội dung (5–2000 ký tự)</Label>
        <Textarea
          id={textId}
          value={body}
          maxLength={2000}
          onChange={(event) => setBody(event.target.value)}
        />
      </div>
      <EvidencePicker files={files} onChange={setFiles} />
      <ErrorText error={mutation.error} />
      <Button
        type="submit"
        className="justify-self-start"
        disabled={mutation.isPending || body.trim().length < 5}
      >
        {mutation.isPending ? 'Đang gửi…' : 'Gửi'}
      </Button>
    </form>
  );
}
