import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, ShieldAlert } from 'lucide-react';
import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { adminApi, adminKeys } from '@/features/admin/api';
import { QueryState } from '@/features/admin/components/AdminBits';
import { BOOKING_STATUS_LABEL } from '@/features/bookings/lib/labels';
import type { BookingStatus } from '@/features/bookings/types';
import { ReasonForm } from '@/features/finance/components/FinanceBits';
import { BookingOverview } from './BookingOverview';

export function AdminBookingDetailPage() {
  const id = Number(useParams().id);
  const client = useQueryClient();
  const [cancelling, setCancelling] = useState(false);
  const detail = useQuery({ queryKey: adminKeys.booking(id), queryFn: () => adminApi.booking(id) });
  const cancel = useMutation({
    mutationFn: (reason: string) => adminApi.cancelBooking(id, reason),
    onSuccess: (data) => {
      client.setQueryData(adminKeys.booking(id), data);
      void client.invalidateQueries({ queryKey: adminKeys.all });
      setCancelling(false);
    },
  });
  const data = detail.data;
  return (
    <div className="grid gap-6">
      <Link to="/admin/bookings" className="w-fit text-sm text-primary hover:underline">
        ← Danh sách lịch dịch vụ
      </Link>
      <QueryState query={detail} label="lịch dịch vụ" />
      {data && (
        <>
          <PageHeader
            eyebrow={`Lịch dịch vụ #${data.booking.id}`}
            title={data.booking.title}
            description={
              BOOKING_STATUS_LABEL[data.booking.status as BookingStatus] ?? data.booking.status
            }
          />
          {data.inspectionStats && data.inspectionStats.inspected > 0 && (
            <p className="rounded-xl border bg-card p-4 text-sm">
              Trong {data.inspectionStats.inspected} lần đến kiểm tra, thợ đã đề xuất tăng giá ở{' '}
              {Math.round((100 * data.inspectionStats.increases) / data.inspectionStats.inspected)}%
              số đơn. Tỷ lệ dừng hoặc hủy sau kiểm tra là{' '}
              {Math.round((100 * data.inspectionStats.stopped) / data.inspectionStats.inspected)}%.
            </p>
          )}
          {cancel.isSuccess && (
            <Alert variant="success">
              <CheckCircle2 aria-hidden="true" />
              <p>Đã hủy lịch dịch vụ. Hai bên đã được thông báo.</p>
            </Alert>
          )}
          {data.cancellable && (
            <section aria-label="Can thiệp" className="grid gap-3 rounded-2xl border bg-card p-4">
              <p className="text-sm text-muted-foreground">
                Lịch chưa bắt đầu thực hiện có thể được quản trị viên hủy (ví dụ một bên bị tạm
                khóa). Thao tác đi qua quy trình lịch dịch vụ, mở lại yêu cầu cho khách hàng và được
                ghi nhật ký.
              </p>
              {cancelling ? (
                <ReasonForm
                  label="Lý do hủy (gửi tới hai bên)"
                  submitLabel="Xác nhận hủy lịch"
                  variant="destructive"
                  pending={cancel.isPending}
                  error={cancel.error}
                  onCancel={() => setCancelling(false)}
                  onSubmit={(reason) => cancel.mutate(reason)}
                >
                  <Alert variant="destructive">
                    <ShieldAlert aria-hidden="true" />
                    <p>
                      Không thể hoàn tác. Lịch sẽ chuyển sang “Đã hủy” với lý do “Quản trị viên hủy
                      lịch”.
                    </p>
                  </Alert>
                </ReasonForm>
              ) : (
                <Button
                  variant="destructive"
                  className="justify-self-start"
                  onClick={() => setCancelling(true)}
                >
                  Hủy lịch dịch vụ
                </Button>
              )}
            </section>
          )}
          <BookingOverview detail={data} />
        </>
      )}
    </div>
  );
}
