import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { adminApi, adminKeys, type OperationFilter } from '@/features/admin/api';
import { QueryState, StatusBadge } from '@/features/admin/components/AdminBits';
import { BOOKING_STATUS_LABEL, PAYMENT_STATUS_LABEL } from '@/features/bookings/lib/labels';
import type { BookingStatus, PaymentStatus } from '@/features/bookings/types';
import { DataTable } from '@/features/finance/components/FinanceBits';
import { money } from '@/features/finance/labels';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { Pager } from '@/pages/admin/finance/shared';
import { OperationFilters } from './OperationFilters';

export function AdminBookingsPage() {
  const [params] = useSearchParams();
  const [filter, setFilter] = useState<OperationFilter>({
    page: 0,
    status: params.get('status') ?? undefined,
  });
  const bookings = useQuery({
    queryKey: adminKeys.bookings(filter),
    queryFn: () => adminApi.bookings(filter),
    placeholderData: keepPreviousData,
  });
  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Vận hành dịch vụ"
        title="Lịch dịch vụ"
        description="Lịch hẹn, tiến độ, thanh toán và khiếu nại. Quản trị viên không sửa trạng thái, giá hay số dư trực tiếp."
      />
      <OperationFilters
        value={filter}
        onChange={setFilter}
        statuses={{ ...BOOKING_STATUS_LABEL, OVERDUE_CONFIRMATION: 'Chờ nghiệm thu từ 48 giờ' }}
        bookings={{ paymentStatuses: PAYMENT_STATUS_LABEL }}
      />
      <QueryState query={bookings} label="lịch dịch vụ" />
      {bookings.data && (
        <>
          <p className="text-sm text-muted-foreground" aria-live="polite">
            {bookings.data.totalElements} lịch dịch vụ
          </p>
          <DataTable
            rows={bookings.data.items}
            rowKey={(row) => row.id}
            empty="Không có lịch phù hợp."
            columns={[
              {
                header: 'Lịch',
                cell: (row) => (
                  <Link
                    to={`/admin/bookings/${row.id}`}
                    className="grid gap-0.5 font-semibold text-primary hover:underline"
                  >
                    #{row.id} · {row.title}
                    <span className="text-xs font-normal text-muted-foreground">
                      {row.category}
                    </span>
                  </Link>
                ),
              },
              {
                header: 'Khách hàng / thợ',
                cell: (row) => (
                  <span className="grid gap-0.5 text-sm">
                    <Link to={`/admin/users/${row.customerId}`} className="hover:underline">
                      {row.customerName}
                    </Link>
                    <Link
                      to={`/admin/users/${row.workerUserId}`}
                      className="text-muted-foreground hover:underline"
                    >
                      {row.workerName}
                    </Link>
                  </span>
                ),
              },
              {
                header: 'Lịch hẹn',
                cell: (row) =>
                  `${row.appointmentDate.split('-').reverse().join('/')} ${row.appointmentTime.slice(0, 5)}`,
              },
              {
                header: 'Trạng thái',
                cell: (row) => (
                  <span className="grid gap-1">
                    {BOOKING_STATUS_LABEL[row.status as BookingStatus] ?? row.status}
                    {row.openCases > 0 && (
                      <StatusBadge label={`${row.openCases} khiếu nại`} tone="warning" />
                    )}
                  </span>
                ),
              },
              {
                header: 'Thanh toán',
                cell: (row) =>
                  PAYMENT_STATUS_LABEL[row.paymentStatus as PaymentStatus] ?? row.paymentStatus,
              },
              {
                header: 'Giá trị',
                align: 'right',
                cell: (row) => money(row.finalTotal ?? row.agreedTotal),
              },
              { header: 'Xác nhận', cell: (row) => formatDateTime(row.confirmedAt) },
            ]}
          />
          <Pager
            page={bookings.data.page}
            totalPages={bookings.data.totalPages}
            onPage={(page) => setFilter((current) => ({ ...current, page }))}
          />
        </>
      )}
    </div>
  );
}
