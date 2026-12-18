import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { adminApi, adminFiles, adminKeys } from '@/features/admin/api';
import { Facts, PrivateImage, QueryState } from '@/features/admin/components/AdminBits';
import { REQUEST_STATUS } from '@/features/admin/labels';
import { BOOKING_STATUS_LABEL } from '@/features/bookings/lib/labels';
import type { BookingStatus } from '@/features/bookings/types';
import { DataTable } from '@/features/finance/components/FinanceBits';
import { money } from '@/features/finance/labels';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { Timeline } from './BookingOverview';

export function AdminServiceRequestDetailPage() {
  const id = Number(useParams().id);
  const detail = useQuery({ queryKey: adminKeys.request(id), queryFn: () => adminApi.request(id) });
  const data = detail.data;
  return (
    <div className="grid gap-6">
      <Link to="/admin/service-requests" className="w-fit text-sm text-primary hover:underline">
        ← Danh sách yêu cầu
      </Link>
      <QueryState query={detail} label="yêu cầu dịch vụ" />
      {data && (
        <>
          <PageHeader
            eyebrow={`Yêu cầu #${data.request.id} · ${data.request.category}`}
            title={data.request.title}
            description={REQUEST_STATUS[data.request.status] ?? data.request.status}
          />
          <div className="grid gap-6 lg:grid-cols-[2fr_1fr]">
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Nội dung yêu cầu
                </CardTitle>
              </CardHeader>
              <CardContent className="grid gap-4">
                <p className="text-sm whitespace-pre-line">{data.description}</p>
                <Facts
                  items={[
                    [
                      'Khách hàng',
                      <Link
                        key="c"
                        to={`/admin/users/${data.request.customerId}`}
                        className="text-primary hover:underline"
                      >
                        {data.request.customerName}
                      </Link>,
                    ],
                    [
                      'Địa chỉ',
                      [data.streetAddress, data.request.wardName, data.request.provinceName]
                        .filter(Boolean)
                        .join(', '),
                    ],
                    [
                      'Thời gian mong muốn',
                      [data.scheduleType, data.preferredDate, data.preferredTime?.slice(0, 5)]
                        .filter(Boolean)
                        .join(' · '),
                    ],
                    [
                      'Ngân sách dự kiến',
                      data.estimatedBudget === null ? '—' : money(data.estimatedBudget),
                    ],
                    ['Tạo lúc', formatDateTime(data.request.createdAt)],
                    [
                      'Báo giá đầu tiên',
                      data.request.firstQuotationAt
                        ? formatDateTime(data.request.firstQuotationAt)
                        : '—',
                    ],
                    ['Lý do hủy', data.cancellationReason],
                  ]}
                />
                {data.attachments.length > 0 && (
                  <ul className="flex flex-wrap gap-3">
                    {data.attachments.map((file) => (
                      <li key={file.id} className="grid gap-1 text-xs text-muted-foreground">
                        {file.filename}
                        {file.contentType.startsWith('image/') ? (
                          <PrivateImage
                            url={adminFiles.requestAttachment(file.id)}
                            alt={file.filename}
                          />
                        ) : (
                          <span>{file.contentType}</span>
                        )}
                      </li>
                    ))}
                  </ul>
                )}
              </CardContent>
            </Card>
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Lịch sử
                </CardTitle>
              </CardHeader>
              <CardContent>
                <Timeline entries={data.history} actionLabel={(action) => action} />
              </CardContent>
            </Card>
          </div>
          <section className="grid gap-3">
            <h2 className="text-lg font-bold">Báo giá</h2>
            <DataTable
              rows={data.quotations}
              rowKey={(row) => row.id}
              empty="Chưa có báo giá."
              columns={[
                { header: 'Thợ', cell: (row) => row.workerName },
                {
                  header: 'Trạng thái',
                  cell: (row) => row.status + (row.closedReason ? ` (${row.closedReason})` : ''),
                },
                {
                  header: 'Lịch đề xuất',
                  cell: (row) =>
                    `${row.appointmentDate.split('-').reverse().join('/')} ${row.appointmentTime.slice(0, 5)}`,
                },
                { header: 'Tổng', align: 'right', cell: (row) => money(row.estimatedTotal) },
                { header: 'Gửi lúc', cell: (row) => formatDateTime(row.submittedAt) },
              ]}
            />
          </section>
          <section className="grid gap-3">
            <h2 className="text-lg font-bold">Lịch dịch vụ</h2>
            <DataTable
              rows={data.bookings}
              rowKey={(row) => row.id}
              empty="Chưa có lịch dịch vụ."
              columns={[
                {
                  header: 'Lịch',
                  cell: (row) => (
                    <Link
                      to={`/admin/bookings/${row.id}`}
                      className="font-semibold text-primary hover:underline"
                    >
                      #{row.id} · {row.workerName}
                    </Link>
                  ),
                },
                {
                  header: 'Trạng thái',
                  cell: (row) => BOOKING_STATUS_LABEL[row.status as BookingStatus] ?? row.status,
                },
                {
                  header: 'Giá trị',
                  align: 'right',
                  cell: (row) => money(row.finalTotal ?? row.agreedTotal),
                },
              ]}
            />
          </section>
        </>
      )}
    </div>
  );
}
