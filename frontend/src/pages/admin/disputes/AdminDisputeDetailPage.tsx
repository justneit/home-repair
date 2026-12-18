import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Info } from 'lucide-react';
import { useId, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { Textarea } from '@/components/ui/textarea';
import {
  adminApi,
  adminFiles,
  adminKeys,
  type CaseDetail,
  type CaseParty,
  type Resolution,
} from '@/features/admin/api';
import {
  Facts,
  LinkButton,
  PrivateImage,
  QueryState,
  StatusBadge,
} from '@/features/admin/components/AdminBits';
import {
  ACCOUNT_STATUS,
  BOOKING_DECISION,
  DISPUTE_CATEGORY,
  DISPUTE_OUTCOME,
  DISPUTE_STATUS,
  ENTRY_KIND,
  label,
  PAYMENT_DECISION,
  ROLE_LABEL,
  toneOf,
} from '@/features/admin/labels';
import { BOOKING_STATUS_LABEL } from '@/features/bookings/lib/labels';
import type { BookingStatus } from '@/features/bookings/types';
import { ErrorText } from '@/features/finance/components/FinanceBits';
import { money } from '@/features/finance/labels';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { BookingOverview } from '@/pages/admin/operations/BookingOverview';

const VISIBILITY: Record<string, string> = {
  ALL: 'Hai bên thấy',
  CUSTOMER: 'Khách hàng thấy',
  WORKER: 'Thợ thấy',
  ADMIN: 'Chỉ quản trị viên',
};

export function AdminDisputeDetailPage() {
  const id = Number(useParams().id);
  const client = useQueryClient();
  const [message, setMessage] = useState('');
  const detail = useQuery({ queryKey: adminKeys.dispute(id), queryFn: () => adminApi.dispute(id) });
  const onDone = (text: string) => (data: CaseDetail) => {
    client.setQueryData(adminKeys.dispute(id), data);
    void client.invalidateQueries({ queryKey: adminKeys.all });
    setMessage(text);
  };
  const review = useMutation({
    mutationFn: (revision: number) => adminApi.reviewDispute(id, revision),
    onSuccess: onDone('Bạn đang phụ trách hồ sơ này.'),
  });
  const close = useMutation({
    mutationFn: (revision: number) => adminApi.closeDispute(id, revision),
    onSuccess: onDone('Đã đóng hồ sơ.'),
  });
  const data = detail.data;

  return (
    <div className="grid gap-6">
      <Link to="/admin/disputes" className="w-fit text-sm text-primary hover:underline">
        ← Danh sách khiếu nại
      </Link>
      <QueryState query={detail} label="hồ sơ khiếu nại" />
      {data && (
        <>
          <PageHeader
            eyebrow={`Khiếu nại #${data.row.id} · Lịch #${data.row.bookingId}`}
            title={DISPUTE_CATEGORY[data.row.category] ?? data.row.category}
            description={`Mở bởi ${ROLE_LABEL[data.row.openedByRole]?.toLowerCase()} lúc ${formatDateTime(data.row.createdAt)} · lịch đang ở trạng thái “${BOOKING_STATUS_LABEL[data.options.bookingStatus as BookingStatus] ?? data.options.bookingStatus}”`}
            actions={
              <>
                <StatusBadge
                  label={label(DISPUTE_STATUS, data.row.status)}
                  tone={toneOf(DISPUTE_STATUS, data.row.status)}
                />
                {data.row.serviceSuspended && <StatusBadge label="Dịch vụ tạm dừng" tone="info" />}
                {data.row.paymentHeld && <StatusBadge label="Thanh toán đang giữ" tone="info" />}
              </>
            }
          />
          {message && (
            <Alert variant="success">
              <CheckCircle2 aria-hidden="true" />
              <p>{message}</p>
            </Alert>
          )}
          <div className="grid gap-6 lg:grid-cols-[3fr_2fr]">
            <div className="grid content-start gap-6">
              <Card>
                <CardHeader>
                  <CardTitle as="h2" className="text-lg">
                    Nội dung khiếu nại
                  </CardTitle>
                </CardHeader>
                <CardContent className="grid gap-3 text-sm">
                  <p className="whitespace-pre-line">{data.description}</p>
                  {data.desiredOutcome && (
                    <p className="text-muted-foreground">Mong muốn: {data.desiredOutcome}</p>
                  )}
                  {data.resolutionSummary && (
                    <Alert variant="success">
                      <CheckCircle2 aria-hidden="true" />
                      <div className="grid gap-1">
                        <p className="font-semibold">
                          {label(DISPUTE_OUTCOME, data.row.outcome)} —{' '}
                          {data.resolvedBy ?? 'Hệ thống'}
                          {data.resolvedAt ? `, ${formatDateTime(data.resolvedAt)}` : ''}
                        </p>
                        <p>{data.resolutionSummary}</p>
                        {data.resolutionActions && (
                          <p className="text-xs">{data.resolutionActions}</p>
                        )}
                      </div>
                    </Alert>
                  )}
                </CardContent>
              </Card>
              <Card>
                <CardHeader>
                  <CardTitle as="h2" className="text-lg">
                    Diễn biến, trình bày và bằng chứng
                  </CardTitle>
                </CardHeader>
                <CardContent>
                  <ol className="grid gap-4">
                    {data.entries.map((entry) => {
                      const files = data.attachments.filter((file) => file.entryId === entry.id);
                      return (
                        <li key={entry.id} className="grid gap-1.5 rounded-xl border p-3 text-sm">
                          <div className="flex flex-wrap items-center justify-between gap-2">
                            <span className="font-semibold">
                              {ENTRY_KIND[entry.kind] ?? entry.kind} ·{' '}
                              {entry.authorName ?? ROLE_LABEL[entry.authorRole] ?? entry.authorRole}
                              <span className="font-normal text-muted-foreground">
                                {' '}
                                ({ROLE_LABEL[entry.authorRole] ?? entry.authorRole})
                              </span>
                            </span>
                            <span className="text-xs text-muted-foreground">
                              {VISIBILITY[entry.visibility]} · {formatDateTime(entry.createdAt)}
                            </span>
                          </div>
                          {entry.kind === 'STATUS_CHANGE' && (
                            <p className="text-muted-foreground">
                              {label(DISPUTE_STATUS, entry.fromStatus)} →{' '}
                              {label(DISPUTE_STATUS, entry.toStatus)}
                            </p>
                          )}
                          {entry.body && <p className="whitespace-pre-line">{entry.body}</p>}
                          {files.length > 0 && (
                            <ul className="flex flex-wrap gap-3">
                              {files.map((file) => (
                                <li key={file.id}>
                                  <PrivateImage
                                    url={adminFiles.evidence(data.row.id, file.id)}
                                    alt={`Bằng chứng của ${ROLE_LABEL[file.uploaderRole]?.toLowerCase()}`}
                                  />
                                </li>
                              ))}
                            </ul>
                          )}
                        </li>
                      );
                    })}
                  </ol>
                  <p className="mt-3 text-xs text-muted-foreground">
                    Mỗi lần mở ảnh bằng chứng được ghi vào nhật ký truy cập dữ liệu hạn chế.
                  </p>
                </CardContent>
              </Card>
            </div>
            <div className="grid content-start gap-6">
              <Card>
                <CardHeader>
                  <CardTitle as="h2" className="text-lg">
                    Các bên
                  </CardTitle>
                </CardHeader>
                <CardContent className="grid gap-4">
                  <PartyFacts party={data.customer} />
                  <PartyFacts party={data.worker} />
                  {data.chatAvailable && (
                    <LinkButton to={`/admin/chat-disputes/${data.row.bookingId}`}>
                      Xem lịch sử tin nhắn (có ghi nhật ký)
                    </LinkButton>
                  )}
                </CardContent>
              </Card>
              {data.paymentDispute && (
                <Card>
                  <CardHeader>
                    <CardTitle as="h2" className="text-lg">
                      Tranh chấp thanh toán liên kết
                    </CardTitle>
                  </CardHeader>
                  <CardContent>
                    <Facts
                      items={[
                        [
                          'Mã',
                          `#${data.paymentDispute.id} · hóa đơn #${data.paymentDispute.invoiceId}`,
                        ],
                        [
                          'Giai đoạn',
                          data.paymentDispute.stage === 'BEFORE_PAYMENT'
                            ? 'Trước thanh toán'
                            : 'Sau thanh toán',
                        ],
                        [
                          'Trạng thái',
                          data.paymentDispute.status === 'OPEN' ? 'Đang giữ' : 'Đã xử lý',
                        ],
                        ['Số tiền giữ', money(data.paymentDispute.heldAmount)],
                        [
                          'Kết quả',
                          data.paymentDispute.outcome
                            ? label(PAYMENT_DECISION, data.paymentDispute.outcome)
                            : '—',
                        ],
                      ]}
                    />
                  </CardContent>
                </Card>
              )}
              <Card>
                <CardHeader>
                  <CardTitle as="h2" className="text-lg">
                    Xử lý hồ sơ
                  </CardTitle>
                </CardHeader>
                <CardContent className="grid gap-4">
                  {['OPEN', 'AWAITING_EVIDENCE'].includes(data.row.status) && (
                    <div className="grid gap-2">
                      <Button
                        className="justify-self-start"
                        disabled={review.isPending}
                        onClick={() => review.mutate(data.revision)}
                      >
                        {data.row.status === 'OPEN'
                          ? 'Nhận xử lý và bắt đầu xem xét'
                          : 'Tiếp tục xem xét (không chờ thêm)'}
                      </Button>
                      <ErrorText error={review.error} />
                    </div>
                  )}
                  {['OPEN', 'UNDER_REVIEW', 'AWAITING_EVIDENCE'].includes(data.row.status) ? (
                    <>
                      <EvidenceRequestForm
                        detail={data}
                        onDone={onDone('Đã gửi yêu cầu bổ sung bằng chứng.')}
                      />
                      <ResolutionForm
                        detail={data}
                        onDone={onDone('Đã lưu kết luận và thông báo cho hai bên.')}
                      />
                    </>
                  ) : data.row.status === 'RESOLVED' ? (
                    <div className="grid gap-2">
                      <p className="text-sm text-muted-foreground">
                        Đóng hồ sơ khi mọi bước tiếp theo (ví dụ hoàn tiền) đã hoàn tất.
                      </p>
                      <Button
                        variant="outline"
                        className="justify-self-start"
                        disabled={close.isPending}
                        onClick={() => close.mutate(data.revision)}
                      >
                        Đóng hồ sơ
                      </Button>
                      <ErrorText error={close.error} />
                    </div>
                  ) : (
                    <p className="text-sm text-muted-foreground">Hồ sơ đã kết thúc.</p>
                  )}
                  <NoteForm caseId={data.row.id} onDone={onDone('Đã thêm ghi chú nội bộ.')} />
                </CardContent>
              </Card>
            </div>
          </div>
          <section aria-labelledby="booking-context" className="grid gap-4">
            <h2 id="booking-context" className="text-xl font-bold">
              Lịch dịch vụ, báo giá và thanh toán
            </h2>
            <BookingOverview detail={data.booking} />
          </section>
        </>
      )}
    </div>
  );
}

function PartyFacts({ party }: { party: CaseParty }) {
  return (
    <div className="grid gap-1 rounded-xl border p-3 text-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Link
          to={`/admin/users/${party.userId}`}
          className="font-semibold text-primary hover:underline"
        >
          {party.name}
        </Link>
        <StatusBadge
          label={label(ACCOUNT_STATUS, party.accountStatus)}
          tone={toneOf(ACCOUNT_STATUS, party.accountStatus)}
        />
      </div>
      <p className="text-xs text-muted-foreground">
        {ROLE_LABEL[party.role]} · {party.casesAsParty} khiếu nại · {party.warnings} cảnh báo ·{' '}
        {party.activeBookings} lịch đang mở
      </p>
    </div>
  );
}

function EvidenceRequestForm({
  detail,
  onDone,
}: {
  detail: CaseDetail;
  onDone: (data: CaseDetail) => void;
}) {
  const id = useId();
  const [open, setOpen] = useState(false);
  const [from, setFrom] = useState('BOTH');
  const [text, setText] = useState('');
  const mutation = useMutation({
    mutationFn: () =>
      adminApi.requestEvidence(detail.row.id, {
        revision: detail.revision,
        from,
        message: text.trim(),
      }),
    onSuccess: (data) => {
      onDone(data);
      setOpen(false);
      setText('');
    },
  });
  if (!open) {
    return (
      <Button variant="outline" className="justify-self-start" onClick={() => setOpen(true)}>
        Yêu cầu bổ sung bằng chứng
      </Button>
    );
  }
  function submit(event: FormEvent) {
    event.preventDefault();
    if (text.trim().length >= 10) mutation.mutate();
  }
  return (
    <form onSubmit={submit} className="grid gap-3 rounded-xl border bg-background p-3">
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-from`}>Gửi tới</Label>
        <NativeSelect
          id={`${id}-from`}
          value={from}
          onChange={(event) => setFrom(event.target.value)}
        >
          <option value="BOTH">Cả hai bên</option>
          <option value="CUSTOMER">Khách hàng</option>
          <option value="WORKER">Thợ</option>
        </NativeSelect>
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-text`}>Nội dung cần bổ sung (10–1000 ký tự)</Label>
        <Textarea
          id={`${id}-text`}
          value={text}
          maxLength={1000}
          onChange={(event) => setText(event.target.value)}
        />
      </div>
      <ErrorText error={mutation.error} />
      <div className="flex gap-2">
        <Button type="submit" disabled={mutation.isPending || text.trim().length < 10}>
          Gửi yêu cầu
        </Button>
        <Button type="button" variant="ghost" onClick={() => setOpen(false)}>
          Hủy
        </Button>
      </div>
    </form>
  );
}

function NoteForm({ caseId, onDone }: { caseId: number; onDone: (data: CaseDetail) => void }) {
  const id = useId();
  const [text, setText] = useState('');
  const mutation = useMutation({
    mutationFn: () => adminApi.noteDispute(caseId, text.trim()),
    onSuccess: (data) => {
      onDone(data);
      setText('');
    },
  });
  return (
    <form
      onSubmit={(event) => {
        event.preventDefault();
        if (text.trim().length >= 3) mutation.mutate();
      }}
      className="grid gap-2 border-t pt-3"
    >
      <Label htmlFor={id}>Ghi chú nội bộ (chỉ quản trị viên thấy)</Label>
      <Textarea
        id={id}
        value={text}
        maxLength={2000}
        onChange={(event) => setText(event.target.value)}
      />
      <ErrorText error={mutation.error} />
      <Button
        type="submit"
        variant="outline"
        size="sm"
        className="justify-self-start"
        disabled={mutation.isPending || text.trim().length < 3}
      >
        Lưu ghi chú
      </Button>
    </form>
  );
}

function amount(value: string) {
  const parsed = Number(value.replace(/\D/g, ''));
  return Number.isFinite(parsed) ? parsed : 0;
}

function ResolutionForm({
  detail,
  onDone,
}: {
  detail: CaseDetail;
  onDone: (data: CaseDetail) => void;
}) {
  const id = useId();
  const options = detail.options;
  const [open, setOpen] = useState(false);
  const [outcome, setOutcome] = useState('PARTIALLY_UPHELD');
  const [summary, setSummary] = useState('');
  const [bookingAction, setBookingAction] = useState(options.bookingDecisionRequired ? '' : 'NONE');
  const [labor, setLabor] = useState('');
  const [material, setMaterial] = useState('');
  const [inspectionOnly, setInspectionOnly] = useState(false);
  const [paymentOutcome, setPaymentOutcome] = useState('');
  const [payLabor, setPayLabor] = useState('');
  const [payMaterial, setPayMaterial] = useState('');
  const [refundCommissionable, setRefundCommissionable] = useState('');
  const [refundMaterial, setRefundMaterial] = useState('');
  const [confirmCash, setConfirmCash] = useState(false);
  const [sanction, setSanction] = useState('');
  const [confirmed, setConfirmed] = useState(false);
  const [error, setError] = useState('');
  const mutation = useMutation({
    mutationFn: (body: Resolution) => adminApi.resolveDispute(detail.row.id, body),
    onSuccess: (data) => {
      onDone(data);
      setOpen(false);
    },
  });

  if (!open) {
    return (
      <Button variant="highlight" className="justify-self-start" onClick={() => setOpen(true)}>
        Ra kết luận
      </Button>
    );
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    if (summary.trim().length < 10) return setError('Nhập kết luận (ít nhất 10 ký tự).');
    if (options.bookingDecisionRequired && (!bookingAction || bookingAction === 'NONE'))
      return setError('Dịch vụ đang tạm dừng: chọn cách xử lý lịch dịch vụ.');
    if (options.paymentDecisionRequired && !paymentOutcome)
      return setError('Chọn cách xử lý thanh toán đang giữ.');
    if (outcome === 'DISMISSED' && paymentOutcome === 'REFUNDED')
      return setError('Không thể hoàn tiền khi bác bỏ khiếu nại.');
    if (!confirmed) return setError('Vui lòng xác nhận trước khi lưu kết luận.');
    setError('');
    const [target, kind] = sanction ? sanction.split(':') : [];
    mutation.mutate({
      revision: detail.revision,
      outcome,
      summary: summary.trim(),
      booking:
        bookingAction && bookingAction !== 'NONE'
          ? bookingAction === 'SETTLE'
            ? {
                action: bookingAction,
                laborCost: amount(labor),
                materialCost: inspectionOnly ? 0 : amount(material),
                inspectionOnly,
              }
            : { action: bookingAction }
          : null,
      payment: paymentOutcome
        ? {
            outcome: paymentOutcome,
            ...(paymentOutcome === 'ADJUSTED'
              ? {
                  laborCost: amount(payLabor),
                  materialCost: amount(payMaterial),
                  inspectionOnly: false,
                }
              : {}),
            ...(paymentOutcome === 'REFUNDED'
              ? {
                  refundCommissionable: amount(refundCommissionable),
                  refundMaterial: amount(refundMaterial),
                }
              : {}),
            ...(paymentOutcome === 'PAYABLE' && options.cashPending ? { confirmCash } : {}),
          }
        : null,
      sanction: target ? { target, kind } : null,
    });
  }

  return (
    <form onSubmit={submit} className="grid gap-4 rounded-xl border bg-background p-3" noValidate>
      <Alert>
        <Info aria-hidden="true" />
        <p className="text-sm">
          Kết luận áp dụng qua quy trình lịch dịch vụ và tài chính hiện có (không sửa số dư trực
          tiếp). Hai bên nhận thông báo; mọi thao tác được ghi nhật ký.
        </p>
      </Alert>
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-outcome`}>Kết luận</Label>
        <NativeSelect
          id={`${id}-outcome`}
          value={outcome}
          onChange={(event) => setOutcome(event.target.value)}
        >
          {Object.entries(DISPUTE_OUTCOME).map(([key, text]) => (
            <option key={key} value={key}>
              {text}
            </option>
          ))}
        </NativeSelect>
      </div>
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-summary`}>Giải thích kết luận (gửi tới hai bên)</Label>
        <Textarea
          id={`${id}-summary`}
          value={summary}
          maxLength={1000}
          onChange={(event) => setSummary(event.target.value)}
        />
      </div>
      {options.bookingActions.length > 0 && (
        <fieldset className="grid gap-2">
          <legend className="mb-1 text-sm font-semibold">
            Lịch dịch vụ {options.bookingDecisionRequired ? '(bắt buộc)' : '(tùy chọn)'}
          </legend>
          {!options.bookingDecisionRequired && (
            <Choice
              name={`${id}-booking`}
              value="NONE"
              checked={bookingAction === 'NONE'}
              onChange={setBookingAction}
              label="Không thay đổi lịch"
            />
          )}
          {options.bookingActions.map((action) => (
            <Choice
              key={action}
              name={`${id}-booking`}
              value={action}
              checked={bookingAction === action}
              onChange={setBookingAction}
              label={BOOKING_DECISION[action]?.label ?? action}
              hint={BOOKING_DECISION[action]?.hint}
            />
          ))}
          {bookingAction === 'SETTLE' && (
            <div className="grid gap-2 sm:grid-cols-2">
              <MoneyInput label="Tiền công (₫)" value={labor} onChange={setLabor} />
              <MoneyInput
                label="Vật tư (₫)"
                value={material}
                onChange={setMaterial}
                disabled={inspectionOnly}
              />
              <label className="flex items-center gap-2 text-sm sm:col-span-2">
                <input
                  type="checkbox"
                  className="size-4 accent-primary"
                  checked={inspectionOnly}
                  onChange={(event) => setInspectionOnly(event.target.checked)}
                />
                Chỉ tính phí kiểm tra
              </label>
            </div>
          )}
        </fieldset>
      )}
      {options.paymentOutcomes.length > 0 && (
        <fieldset className="grid gap-2">
          <legend className="mb-1 text-sm font-semibold">Thanh toán đang giữ (bắt buộc)</legend>
          {options.paymentOutcomes.map((value) => (
            <Choice
              key={value}
              name={`${id}-payment`}
              value={value}
              checked={paymentOutcome === value}
              onChange={setPaymentOutcome}
              label={PAYMENT_DECISION[value] ?? value}
            />
          ))}
          {paymentOutcome === 'ADJUSTED' && (
            <div className="grid gap-2 sm:grid-cols-2">
              <MoneyInput label="Tiền công mới (₫)" value={payLabor} onChange={setPayLabor} />
              <MoneyInput label="Vật tư mới (₫)" value={payMaterial} onChange={setPayMaterial} />
            </div>
          )}
          {paymentOutcome === 'REFUNDED' && (
            <div className="grid gap-2 sm:grid-cols-2">
              <MoneyInput
                label="Hoàn phần công / phí (₫)"
                value={refundCommissionable}
                onChange={setRefundCommissionable}
              />
              <MoneyInput
                label="Hoàn phần vật tư (₫)"
                value={refundMaterial}
                onChange={setRefundMaterial}
              />
              <p className="text-xs text-muted-foreground sm:col-span-2">
                Hoa hồng được hoàn lại theo tỷ lệ; thanh toán VNPay được gửi hoàn tự động sau khi
                lưu.
              </p>
            </div>
          )}
          {paymentOutcome === 'PAYABLE' && options.cashPending && (
            <label className="flex items-center gap-2 text-sm">
              <input
                type="checkbox"
                className="size-4 accent-primary"
                checked={confirmCash}
                onChange={(event) => setConfirmCash(event.target.checked)}
              />
              Đồng thời xác nhận khách hàng đã trả tiền mặt
            </label>
          )}
        </fieldset>
      )}
      <div className="grid gap-1.5">
        <Label htmlFor={`${id}-sanction`}>Xử lý tài khoản (tùy chọn)</Label>
        <NativeSelect
          id={`${id}-sanction`}
          value={sanction}
          onChange={(event) => setSanction(event.target.value)}
        >
          <option value="">Không</option>
          <option value="CUSTOMER:WARNING">Cảnh báo khách hàng</option>
          <option value="WORKER:WARNING">Cảnh báo thợ</option>
          <option value="CUSTOMER:SUSPEND">Tạm khóa khách hàng</option>
          <option value="WORKER:SUSPEND">Tạm khóa thợ</option>
        </NativeSelect>
      </div>
      <label className="flex items-start gap-2 text-sm">
        <input
          type="checkbox"
          className="mt-0.5 size-4 accent-primary"
          checked={confirmed}
          onChange={(event) => setConfirmed(event.target.checked)}
        />
        Tôi đã xem xét bằng chứng của cả hai bên và xác nhận áp dụng kết luận này.
      </label>
      {error && (
        <p role="alert" className="text-sm text-destructive-strong">
          {error}
        </p>
      )}
      <ErrorText error={mutation.error} />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" variant="highlight" disabled={mutation.isPending}>
          {mutation.isPending ? 'Đang lưu…' : 'Lưu kết luận'}
        </Button>
        <Button type="button" variant="ghost" onClick={() => setOpen(false)}>
          Quay lại
        </Button>
      </div>
    </form>
  );
}

function Choice({
  name,
  value,
  checked,
  onChange,
  label: text,
  hint,
}: {
  name: string;
  value: string;
  checked: boolean;
  onChange: (value: string) => void;
  label: string;
  hint?: string;
}) {
  return (
    <label className="flex items-start gap-2 rounded-lg border bg-card p-2.5 text-sm has-[:checked]:border-primary">
      <input
        type="radio"
        name={name}
        value={value}
        checked={checked}
        onChange={() => onChange(value)}
        className="mt-0.5 size-4 accent-primary"
      />
      <span className="grid gap-0.5">
        <span className="font-medium">{text}</span>
        {hint && <span className="text-xs text-muted-foreground">{hint}</span>}
      </span>
    </label>
  );
}

function MoneyInput({
  label: text,
  value,
  onChange,
  disabled,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  disabled?: boolean;
}) {
  const id = useId();
  return (
    <div className="grid gap-1.5">
      <Label htmlFor={id}>{text}</Label>
      <Input
        id={id}
        inputMode="numeric"
        value={value}
        disabled={disabled}
        onChange={(event) => onChange(event.target.value)}
      />
    </div>
  );
}
