import { keepPreviousData, useMutation, useQuery } from '@tanstack/react-query';
import { useId, useState } from 'react';
import { Link } from 'react-router';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { adminFinanceApi } from '@/features/finance/admin-api';
import { financeKeys } from '@/features/finance/api';
import {
  AmountForm,
  DataTable,
  MoneyLine,
  ProviderBadge,
  ReasonForm,
  StatusBadge,
} from '@/features/finance/components/FinanceBits';
import {
  ATTEMPT_STATUS,
  CASH_STATUS,
  INVOICE_STATUS,
  METHOD_LABEL,
  money,
  REFUND_STATUS,
  transactionLabel,
} from '@/features/finance/labels';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { Pager } from '@/pages/admin/finance/shared';
import { useAdminRefresh } from '@/pages/admin/finance/use-admin-refresh';

export function PaymentsSection() {
  const ids = { status: useId(), method: useId(), q: useId() };
  const [status, setStatus] = useState('');
  const [method, setMethod] = useState('');
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const list = useQuery({
    queryKey: [...financeKeys.admin, 'payments', status, method, q, page],
    queryFn: () => adminFinanceApi.payments(status, method, q, page),
    placeholderData: keepPreviousData,
  });
  return (
    <div className="grid gap-4">
      <div className="grid gap-3 sm:grid-cols-3">
        <div className="grid gap-1.5">
          <Label htmlFor={ids.q}>Tìm kiếm</Label>
          <Input
            id={ids.q}
            value={q}
            placeholder="Yêu cầu, khách hàng, biên nhận"
            onChange={(event) => {
              setQ(event.target.value);
              setPage(0);
            }}
          />
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={ids.status}>Trạng thái</Label>
          <NativeSelect
            id={ids.status}
            value={status}
            onChange={(event) => {
              setStatus(event.target.value);
              setPage(0);
            }}
          >
            <option value="">Tất cả</option>
            {Object.entries(INVOICE_STATUS).map(([value, { label }]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </NativeSelect>
        </div>
        <div className="grid gap-1.5">
          <Label htmlFor={ids.method}>Phương thức</Label>
          <NativeSelect
            id={ids.method}
            value={method}
            onChange={(event) => {
              setMethod(event.target.value);
              setPage(0);
            }}
          >
            <option value="">Tất cả</option>
            <option value="VNPAY">VNPay</option>
            <option value="CASH">Tiền mặt</option>
          </NativeSelect>
        </div>
      </div>
      {list.isPending && <p role="status">Đang tải…</p>}
      {list.isError && <p role="alert">Không thể tải danh sách thanh toán.</p>}
      {list.data && (
        <>
          <DataTable
            rows={list.data.items}
            rowKey={(row) => row.invoiceId}
            empty="Không có hóa đơn phù hợp."
            columns={[
              {
                header: 'Hóa đơn',
                cell: (row) => (
                  <Link
                    className="font-semibold text-primary underline-offset-4 hover:underline"
                    to={`/admin/finance/payments/${row.invoiceId}`}
                  >
                    #{row.invoiceId} · {row.requestTitle}
                  </Link>
                ),
              },
              { header: 'Khách / Thợ', cell: (row) => `${row.customerName} / ${row.workerName}` },
              {
                header: 'Trạng thái',
                cell: (row) => <StatusBadge {...INVOICE_STATUS[row.status]} />,
              },
              {
                header: 'Phương thức',
                cell: (row) => (row.paymentMethod ? METHOD_LABEL[row.paymentMethod] : '—'),
              },
              { header: 'Tổng', align: 'right', cell: (row) => money(row.totalAmount) },
              { header: 'Phí', align: 'right', cell: (row) => money(row.commissionAmount) },
            ]}
          />
          <Pager page={page} totalPages={list.data.totalPages} onPage={setPage} />
        </>
      )}
    </div>
  );
}

export function PaymentDetailView({ id }: { id: number }) {
  const refresh = useAdminRefresh();
  const detail = useQuery({
    queryKey: [...financeKeys.admin, 'payment', id],
    queryFn: () => adminFinanceApi.payment(id),
  });
  const cash = useMutation({
    mutationFn: ({ paid, reason }: { paid: boolean; reason: string }) =>
      adminFinanceApi.resolveCash(id, paid, reason),
    onSuccess: refresh,
  });
  const [cashOutcome, setCashOutcome] = useState<boolean | null>(null);
  const [refundParts, setRefundParts] = useState<{
    commissionable: number;
    material: number;
  } | null>(null);
  const refund = useMutation({
    mutationFn: (reason: string) =>
      adminFinanceApi.refund(id, refundParts!.commissionable, refundParts!.material, reason),
    onSuccess: async () => {
      setRefundParts(null);
      await refresh();
    },
  });
  const [materialText, setMaterialText] = useState('0');
  const materialId = useId();

  if (detail.isPending) return <p role="status">Đang tải hóa đơn…</p>;
  if (detail.isError) return <p role="alert">Không tìm thấy hóa đơn.</p>;
  const { payment, invoice, attempts, refunds, disputes, ledger, providerEvents } = detail.data;
  const cashRow = detail.data.cash;
  const refundable = invoice.paidAmount - invoice.refundedAmount;

  return (
    <div className="grid gap-6">
      <Link to="/admin/finance/payments" className="text-sm font-semibold text-primary underline">
        ← Danh sách thanh toán
      </Link>
      <div className="grid gap-6 lg:grid-cols-2">
        <Card>
          <CardHeader>
            <CardTitle as="h2" className="flex flex-wrap items-center gap-2 text-lg">
              Hóa đơn #{payment.invoiceId}
              <StatusBadge {...INVOICE_STATUS[payment.status]} />
            </CardTitle>
          </CardHeader>
          <CardContent className="grid gap-3 text-sm">
            <p>
              <span className="font-semibold">{payment.requestTitle}</span>
              <span className="block text-muted-foreground">
                Khách: {payment.customerName} · Thợ: {payment.workerName} · Lịch hẹn #
                {payment.bookingId}
              </span>
            </p>
            <dl className="grid gap-2">
              <MoneyLine label="Tiền công" value={invoice.laborAmount} />
              <MoneyLine label="Vật tư" value={invoice.materialAmount} />
              <MoneyLine label="Phí kiểm tra" value={invoice.inspectionFeeAmount} />
              <MoneyLine label="Tổng" value={invoice.totalAmount} strong />
              <MoneyLine label="Phần tính phí" value={invoice.commissionableAmount} />
              <MoneyLine label="Phí nền tảng" value={invoice.commissionAmount} />
              {invoice.commissionReversed > 0 && (
                <MoneyLine label="Phí đã hoàn" value={-invoice.commissionReversed} />
              )}
              <MoneyLine label="Đã thu" value={invoice.paidAmount} />
              <MoneyLine label="Đã hoàn cho khách" value={invoice.refundedAmount} />
            </dl>
            {payment.receiptNumber && (
              <p>
                Biên nhận: <span className="font-mono">{payment.receiptNumber}</span>
              </p>
            )}
          </CardContent>
        </Card>

        <Card>
          <CardHeader>
            <CardTitle as="h2" className="text-lg">
              Xử lý
            </CardTitle>
          </CardHeader>
          <CardContent className="grid gap-4 text-sm">
            {cashRow && (
              <div className="grid gap-2 rounded-xl border p-3">
                <p className="font-semibold">
                  Tiền mặt: {CASH_STATUS[cashRow.status] ?? cashRow.status}
                </p>
                <p className="text-muted-foreground">
                  Khách:{' '}
                  {cashRow.customerAmount !== null
                    ? money(cashRow.customerAmount)
                    : 'chưa xác nhận'}{' '}
                  · Thợ:{' '}
                  {cashRow.workerAmount !== null ? money(cashRow.workerAmount) : 'chưa xác nhận'}
                </p>
                {cashRow.resolutionNote && <p>Ghi chú: {cashRow.resolutionNote}</p>}
                {(cashRow.status === 'AWAITING' || cashRow.status === 'MISMATCH') &&
                  payment.status === 'PENDING_CASH' &&
                  (cashOutcome === null ? (
                    <div className="flex flex-wrap gap-2">
                      <Button size="sm" onClick={() => setCashOutcome(true)}>
                        Xác nhận đã thanh toán đủ
                      </Button>
                      <Button size="sm" variant="outline" onClick={() => setCashOutcome(false)}>
                        Không ghi nhận
                      </Button>
                    </div>
                  ) : (
                    <ReasonForm
                      label={
                        cashOutcome
                          ? 'Căn cứ xác nhận (bắt buộc)'
                          : 'Lý do không ghi nhận (bắt buộc)'
                      }
                      submitLabel={cashOutcome ? 'Xác nhận thanh toán' : 'Không ghi nhận'}
                      variant={cashOutcome ? 'default' : 'destructive'}
                      pending={cash.isPending}
                      error={cash.error}
                      onCancel={() => setCashOutcome(null)}
                      onSubmit={(reason) =>
                        cash.mutate(
                          { paid: cashOutcome, reason },
                          { onSuccess: () => setCashOutcome(null) },
                        )
                      }
                    />
                  ))}
              </div>
            )}
            {payment.status === 'PAID' && refundable > 0 && (
              <div className="grid gap-2">
                <p className="font-semibold">Hoàn tiền cho khách (còn {money(refundable)})</p>
                {refundParts === null ? (
                  <>
                    <div className="grid gap-1.5">
                      <Label htmlFor={materialId}>Phần vật tư được hoàn (không hoàn phí)</Label>
                      <Input
                        id={materialId}
                        inputMode="numeric"
                        value={materialText}
                        onChange={(event) => setMaterialText(event.target.value)}
                      />
                    </div>
                    <AmountForm
                      label="Phần tiền công/phí kiểm tra được hoàn (phí nền tảng hoàn theo tỷ lệ)"
                      submitLabel="Tiếp tục"
                      initial={0}
                      pending={false}
                      error={null}
                      onSubmit={(commissionable) =>
                        setRefundParts({
                          commissionable,
                          material: Number(materialText.replace(/\D/g, '')) || 0,
                        })
                      }
                    />
                  </>
                ) : (
                  <ReasonForm
                    label={`Lý do hoàn ${money(refundParts.commissionable + refundParts.material)}`}
                    submitLabel="Tạo hoàn tiền"
                    variant="destructive"
                    pending={refund.isPending}
                    error={refund.error}
                    onCancel={() => setRefundParts(null)}
                    onSubmit={(reason) => refund.mutate(reason)}
                  />
                )}
              </div>
            )}
            {refunds.length > 0 && (
              <ul className="grid gap-2">
                {refunds.map((item) => (
                  <li
                    key={item.id}
                    className="flex flex-wrap items-center justify-between gap-2 rounded-xl border p-3"
                  >
                    <span>
                      {money(item.amount)} · {METHOD_LABEL[item.method]}
                      <span className="block text-xs text-muted-foreground">{item.reason}</span>
                    </span>
                    <StatusBadge {...REFUND_STATUS[item.status]} />
                  </li>
                ))}
              </ul>
            )}
            {disputes.map((item) => (
              <p key={item.id} className="rounded-xl border p-3">
                Tranh chấp #{item.id} ({item.status === 'OPEN' ? 'đang mở' : 'đã xử lý'}):{' '}
                {item.reason}{' '}
                <Link className="text-primary underline" to="/admin/finance/disputes">
                  Xử lý
                </Link>
              </p>
            ))}
          </CardContent>
        </Card>
      </div>

      <section className="grid gap-3">
        <h2 className="text-lg font-bold">Giao dịch VNPay</h2>
        <DataTable
          rows={attempts}
          rowKey={(row) => row.id}
          empty="Chưa có giao dịch trực tuyến."
          columns={[
            {
              header: 'Mã',
              cell: (row) => <span className="font-mono text-xs">{row.txnRef}</span>,
            },
            { header: 'Môi trường', cell: (row) => <ProviderBadge mode={row.mode} /> },
            { header: 'Trạng thái', cell: (row) => ATTEMPT_STATUS[row.status] ?? row.status },
            { header: 'Nguồn kết quả', cell: (row) => row.resultSource ?? '—' },
            { header: 'Số tiền', align: 'right', cell: (row) => money(row.amount) },
          ]}
        />
      </section>
      <section className="grid gap-3">
        <h2 className="text-lg font-bold">Bút toán sổ cái</h2>
        <DataTable
          rows={ledger}
          rowKey={(row) => row.id}
          empty="Chưa có bút toán."
          columns={[
            { header: 'Loại', cell: (row) => transactionLabel(row.type) },
            { header: 'Thời gian', cell: (row) => formatDateTime(row.createdAt) },
            { header: 'Khả dụng', align: 'right', cell: (row) => money(row.available, true) },
            { header: 'Chờ', align: 'right', cell: (row) => money(row.pending, true) },
            { header: 'Ký quỹ', align: 'right', cell: (row) => money(row.deposit, true) },
            { header: 'Công nợ', align: 'right', cell: (row) => money(row.debt, true) },
          ]}
        />
      </section>
      <section className="grid gap-3">
        <h2 className="text-lg font-bold">Sự kiện từ cổng thanh toán</h2>
        <DataTable
          rows={providerEvents}
          rowKey={(row) => row.id}
          empty="Chưa có sự kiện."
          columns={[
            { header: 'Loại', cell: (row) => row.kind },
            { header: 'Chữ ký', cell: (row) => (row.signatureValid ? 'Hợp lệ' : 'Không hợp lệ') },
            { header: 'Kết quả', cell: (row) => row.outcome },
            { header: 'Thời gian', cell: (row) => formatDateTime(row.createdAt) },
          ]}
        />
      </section>
    </div>
  );
}
