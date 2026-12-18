import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { adminApi, adminKeys, type OperationFilter } from '@/features/admin/api';
import { QueryState } from '@/features/admin/components/AdminBits';
import { REQUEST_STATUS } from '@/features/admin/labels';
import { DataTable } from '@/features/finance/components/FinanceBits';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { Pager } from '@/pages/admin/finance/shared';
import { OperationFilters } from './OperationFilters';

export function AdminServiceRequestsPage() {
  const [filter, setFilter] = useState<OperationFilter>({ page: 0 });
  const requests = useQuery({
    queryKey: adminKeys.requests(filter),
    queryFn: () => adminApi.requests(filter),
    placeholderData: keepPreviousData,
  });
  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Vận hành dịch vụ"
        title="Yêu cầu dịch vụ"
        description="Theo dõi yêu cầu, báo giá nhận được và lịch dịch vụ được tạo. Trang này chỉ để xem; mọi thay đổi đi qua quy trình nghiệp vụ."
      />
      <OperationFilters value={filter} onChange={setFilter} statuses={REQUEST_STATUS} />
      <QueryState query={requests} label="yêu cầu dịch vụ" />
      {requests.data && (
        <>
          <p className="text-sm text-muted-foreground" aria-live="polite">
            {requests.data.totalElements} yêu cầu
          </p>
          <DataTable
            rows={requests.data.items}
            rowKey={(row) => row.id}
            empty="Không có yêu cầu phù hợp."
            columns={[
              {
                header: 'Yêu cầu',
                cell: (row) => (
                  <Link
                    to={`/admin/service-requests/${row.id}`}
                    className="grid gap-0.5 font-semibold text-primary hover:underline"
                  >
                    {row.title}
                    <span className="text-xs font-normal text-muted-foreground">
                      #{row.id} · {row.category}
                    </span>
                  </Link>
                ),
              },
              {
                header: 'Khách hàng',
                cell: (row) => (
                  <Link to={`/admin/users/${row.customerId}`} className="hover:underline">
                    {row.customerName}
                  </Link>
                ),
              },
              {
                header: 'Khu vực',
                cell: (row) => [row.wardName, row.provinceName].filter(Boolean).join(', ') || '—',
              },
              { header: 'Trạng thái', cell: (row) => REQUEST_STATUS[row.status] ?? row.status },
              { header: 'Báo giá', align: 'right', cell: (row) => row.quotations },
              {
                header: 'Lịch',
                cell: (row) =>
                  row.bookingId ? (
                    <Link
                      to={`/admin/bookings/${row.bookingId}`}
                      className="text-primary hover:underline"
                    >
                      #{row.bookingId}
                    </Link>
                  ) : (
                    '—'
                  ),
              },
              { header: 'Tạo lúc', cell: (row) => formatDateTime(row.createdAt) },
            ]}
          />
          <Pager
            page={requests.data.page}
            totalPages={requests.data.totalPages}
            onPage={(page) => setFilter((current) => ({ ...current, page }))}
          />
        </>
      )}
    </div>
  );
}
