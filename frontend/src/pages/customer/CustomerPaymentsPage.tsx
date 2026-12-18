import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { customerPaymentsApi, financeKeys } from '@/features/finance/api';
import { DataTable, StatusBadge } from '@/features/finance/components/FinanceBits';
import { INVOICE_STATUS, METHOD_LABEL, money } from '@/features/finance/labels';
import { formatDateTime } from '@/features/service-requests/lib/labels';

/** The customer's invoices and receipts; each links to the booking where it is paid. */
export function CustomerPaymentsPage() {
  const payments = useQuery({
    queryKey: financeKeys.customerPayments,
    queryFn: customerPaymentsApi.list,
  });
  return (
    <div className="grid gap-6">
      <PageHeader
        title="Thanh toán"
        description="Hóa đơn, biên nhận và hoàn tiền của các yêu cầu sửa chữa. Thanh toán sau khi bạn xác nhận kết quả dịch vụ."
      />
      {payments.isPending && <p role="status">Đang tải hóa đơn…</p>}
      {payments.isError && <p role="alert">Không thể tải hóa đơn.</p>}
      {payments.data && (
        <DataTable
          rows={payments.data}
          rowKey={(row) => row.invoiceId}
          empty="Bạn chưa có hóa đơn nào."
          columns={[
            {
              header: 'Yêu cầu',
              cell: (row) => (
                <Link
                  to={`/customer/requests/${row.requestId}`}
                  className="rounded font-semibold text-primary underline-offset-4 outline-none hover:underline focus-visible:ring-[3px] focus-visible:ring-ring/40"
                >
                  {row.requestTitle}
                </Link>
              ),
            },
            {
              header: 'Trạng thái',
              cell: (row) => (
                <StatusBadge
                  label={INVOICE_STATUS[row.status].label}
                  tone={INVOICE_STATUS[row.status].tone}
                />
              ),
            },
            {
              header: 'Phương thức',
              cell: (row) => (row.paymentMethod ? METHOD_LABEL[row.paymentMethod] : '—'),
            },
            { header: 'Số tiền', align: 'right', cell: (row) => money(row.totalAmount) },
            {
              header: 'Đã hoàn',
              align: 'right',
              cell: (row) => (row.refundedAmount > 0 ? money(row.refundedAmount) : '—'),
            },
            {
              header: 'Biên nhận',
              cell: (row) =>
                row.receiptNumber ? (
                  <span>
                    <span className="font-mono text-xs">{row.receiptNumber}</span>
                    {row.paidAt && (
                      <span className="block text-xs text-muted-foreground">
                        {formatDateTime(row.paidAt)}
                      </span>
                    )}
                  </span>
                ) : (
                  '—'
                ),
            },
          ]}
        />
      )}
    </div>
  );
}
