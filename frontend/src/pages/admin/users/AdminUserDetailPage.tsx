import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, ShieldAlert } from 'lucide-react';
import { useState } from 'react';
import { Link, useParams } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { adminApi, adminKeys, type BookingBrief } from '@/features/admin/api';
import { Facts, LinkButton, QueryState, StatusBadge } from '@/features/admin/components/AdminBits';
import {
  ACCOUNT_ACTION_LABEL,
  ACCOUNT_STATUS,
  AVAILABILITY_LABEL,
  DISPUTE_CATEGORY,
  DISPUTE_STATUS,
  label,
  REQUEST_STATUS,
  ROLE_LABEL,
  toneOf,
  VERIFICATION_STATUS,
} from '@/features/admin/labels';
import { BOOKING_STATUS_LABEL, PAYMENT_STATUS_LABEL } from '@/features/bookings/lib/labels';
import type { BookingStatus, PaymentStatus } from '@/features/bookings/types';
import { DataTable, ReasonForm } from '@/features/finance/components/FinanceBits';
import { money } from '@/features/finance/labels';
import { formatDateTime } from '@/features/service-requests/lib/labels';

type Action = 'suspend' | 'restore' | 'warn';

const ACTION_TEXT: Record<Action, { button: string; label: string; warning: string }> = {
  suspend: {
    button: 'Tạm khóa tài khoản',
    label: 'Lý do tạm khóa (người dùng sẽ được thông báo)',
    warning:
      'Người dùng bị đăng xuất khỏi mọi thiết bị và không thể tạo yêu cầu, báo giá hay giao dịch mới. Lịch sử, lịch dịch vụ và nghĩa vụ tài chính được giữ nguyên để xử lý tiếp.',
  },
  restore: {
    button: 'Khôi phục tài khoản',
    label: 'Lý do khôi phục',
    warning: 'Người dùng có thể đăng nhập và hoạt động trở lại.',
  },
  warn: {
    button: 'Gửi cảnh báo',
    label: 'Nội dung cảnh báo',
    warning: 'Cảnh báo được lưu vào hồ sơ vi phạm và gửi thông báo cho người dùng.',
  },
};

export function AdminUserDetailPage() {
  const id = Number(useParams().id);
  const client = useQueryClient();
  const [action, setAction] = useState<Action | null>(null);
  const [done, setDone] = useState('');
  const detail = useQuery({ queryKey: adminKeys.user(id), queryFn: () => adminApi.user(id) });
  const mutation = useMutation({
    mutationFn: ({ kind, reason }: { kind: Action; reason: string }) =>
      kind === 'suspend'
        ? adminApi.suspend(id, reason)
        : kind === 'restore'
          ? adminApi.restore(id, reason)
          : adminApi.warn(id, reason),
    onSuccess: (data, variables) => {
      client.setQueryData(adminKeys.user(id), data);
      void client.invalidateQueries({ queryKey: adminKeys.all });
      setDone(`${ACTION_TEXT[variables.kind].button}: đã thực hiện.`);
      setAction(null);
    },
  });

  const data = detail.data;
  const account = data?.account;
  const isAdmin = account?.role === 'ADMIN';

  return (
    <div className="grid gap-6">
      <Link to="/admin/users" className="w-fit text-sm text-primary hover:underline">
        ← Danh sách người dùng
      </Link>
      <QueryState query={detail} label="hồ sơ người dùng" />
      {data && account && (
        <>
          <PageHeader
            eyebrow={`${ROLE_LABEL[account.role]} #${account.id}`}
            title={account.fullName}
            description={`Đăng ký ${formatDateTime(account.createdAt)}`}
            actions={
              <StatusBadge
                label={label(ACCOUNT_STATUS, account.status)}
                tone={toneOf(ACCOUNT_STATUS, account.status)}
              />
            }
          />
          {done && (
            <Alert variant="success">
              <CheckCircle2 aria-hidden="true" />
              <p>{done}</p>
            </Alert>
          )}
          <div className="grid gap-6 lg:grid-cols-[2fr_1fr]">
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Thông tin tài khoản
                </CardTitle>
              </CardHeader>
              <CardContent>
                <Facts
                  items={[
                    ['Email', account.email],
                    ['Số điện thoại', account.phoneNumber],
                    ['Đăng nhập Google', data.googleLinked ? 'Đã liên kết' : 'Không'],
                    [
                      'Đăng nhập gần nhất',
                      data.activity.lastSignInAt ? formatDateTime(data.activity.lastSignInAt) : '—',
                    ],
                    [
                      'Yêu cầu dịch vụ',
                      `${data.activity.serviceRequests} (đang mở ${data.activity.openServiceRequests})`,
                    ],
                    [
                      'Lịch dịch vụ',
                      `${data.activity.bookings} · hoàn tất ${data.activity.completedBookings} · đã hủy ${data.activity.cancelledBookings}`,
                    ],
                    ['Khiếu nại liên quan', String(data.activity.disputes)],
                    ['Cảnh báo', String(account.warnings)],
                  ]}
                />
              </CardContent>
            </Card>
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Xử lý tài khoản
                </CardTitle>
              </CardHeader>
              <CardContent className="grid gap-3">
                {isAdmin ? (
                  <p className="text-sm text-muted-foreground">
                    Tài khoản quản trị không thể bị khóa hoặc thay đổi vai trò tại đây.
                  </p>
                ) : action ? (
                  <ReasonForm
                    label={ACTION_TEXT[action].label}
                    submitLabel={`Xác nhận: ${ACTION_TEXT[action].button.toLowerCase()}`}
                    variant={action === 'suspend' ? 'destructive' : 'default'}
                    pending={mutation.isPending}
                    error={mutation.error}
                    onCancel={() => setAction(null)}
                    onSubmit={(reason) => mutation.mutate({ kind: action, reason })}
                  >
                    <Alert variant={action === 'suspend' ? 'destructive' : 'default'}>
                      <ShieldAlert aria-hidden="true" />
                      <p>{ACTION_TEXT[action].warning}</p>
                    </Alert>
                  </ReasonForm>
                ) : (
                  <div className="flex flex-wrap gap-2">
                    {account.status === 'SUSPENDED' ? (
                      <Button onClick={() => setAction('restore')}>Khôi phục tài khoản</Button>
                    ) : (
                      <Button variant="destructive" onClick={() => setAction('suspend')}>
                        Tạm khóa tài khoản
                      </Button>
                    )}
                    <Button variant="outline" onClick={() => setAction('warn')}>
                      Gửi cảnh báo
                    </Button>
                  </div>
                )}
                <p className="text-xs text-muted-foreground">
                  Trạng thái tài khoản độc lập với xác minh thợ, trạng thái nhận việc và hạn chế tài
                  chính (ví bị đóng băng). Không thể xóa tài khoản, xem mật khẩu hay đổi vai trò.
                </p>
              </CardContent>
            </Card>
          </div>

          {data.worker && (
            <Card>
              <CardHeader>
                <CardTitle as="h2" className="text-lg">
                  Hồ sơ thợ
                </CardTitle>
              </CardHeader>
              <CardContent className="grid gap-4">
                <Facts
                  items={[
                    [
                      'Xác minh',
                      <StatusBadge
                        key="v"
                        label={label(VERIFICATION_STATUS, data.worker.verificationStatus)}
                        tone={toneOf(VERIFICATION_STATUS, data.worker.verificationStatus)}
                      />,
                    ],
                    [
                      'Nhận việc',
                      AVAILABILITY_LABEL[data.worker.availability] ?? data.worker.availability,
                    ],
                    [
                      'Đánh giá',
                      data.worker.averageRating === null
                        ? 'Chưa có'
                        : `${data.worker.averageRating}★ (${data.worker.reviewCount} đánh giá)`,
                    ],
                    [
                      'Hoàn thành',
                      `${data.worker.completedBookings} lịch · tỷ lệ ${data.worker.completionRate ?? '—'}${data.worker.completionRate === null ? '' : '%'}`,
                    ],
                    [
                      'Ví',
                      data.worker.wallet
                        ? data.worker.wallet.status === 'FROZEN'
                          ? 'Đang đóng băng'
                          : 'Hoạt động'
                        : '—',
                    ],
                    [
                      'Số dư khả dụng',
                      data.worker.wallet ? money(data.worker.wallet.available) : '—',
                    ],
                    ['Ký quỹ', data.worker.wallet ? money(data.worker.wallet.deposit) : '—'],
                    [
                      'Công nợ',
                      data.worker.wallet
                        ? `${money(data.worker.wallet.debt)} (quá hạn ${money(data.worker.wallet.overdueDebt)})`
                        : '—',
                    ],
                  ]}
                />
                <div className="flex flex-wrap gap-2 text-sm">
                  {(data.worker.currentApplicationId ?? data.worker.approvedApplicationId) && (
                    <LinkButton
                      to={`/admin/worker-verifications/${data.worker.currentApplicationId ?? data.worker.approvedApplicationId}`}
                    >
                      Hồ sơ xác minh
                    </LinkButton>
                  )}
                  {data.worker.wallet && (
                    <LinkButton to={`/admin/finance/wallets/${data.worker.wallet.walletId}`}>
                      Ví và công nợ
                    </LinkButton>
                  )}
                </div>
              </CardContent>
            </Card>
          )}

          <BookingList title="Lịch đang thực hiện" rows={data.activeBookings} />
          <BookingList title="Lịch gần đây" rows={data.recentBookings} />

          {account.role === 'CUSTOMER' && (
            <section className="grid gap-3">
              <h2 className="text-lg font-bold">Yêu cầu dịch vụ gần đây</h2>
              <DataTable
                rows={data.recentRequests}
                rowKey={(row) => row.id}
                empty="Chưa có yêu cầu."
                columns={[
                  {
                    header: 'Yêu cầu',
                    cell: (row) => (
                      <Link
                        to={`/admin/service-requests/${row.id}`}
                        className="font-semibold text-primary hover:underline"
                      >
                        {row.title}
                      </Link>
                    ),
                  },
                  { header: 'Danh mục', cell: (row) => row.category },
                  { header: 'Trạng thái', cell: (row) => REQUEST_STATUS[row.status] ?? row.status },
                  { header: 'Tạo lúc', cell: (row) => formatDateTime(row.createdAt) },
                ]}
              />
            </section>
          )}

          <section className="grid gap-3">
            <h2 className="text-lg font-bold">Khiếu nại</h2>
            <DataTable
              rows={data.disputes}
              rowKey={(row) => row.id}
              empty="Không có khiếu nại."
              columns={[
                {
                  header: 'Hồ sơ',
                  cell: (row) => (
                    <Link
                      to={`/admin/disputes/${row.id}`}
                      className="font-semibold text-primary hover:underline"
                    >
                      #{row.id} · {DISPUTE_CATEGORY[row.category] ?? row.category}
                    </Link>
                  ),
                },
                {
                  header: 'Người mở',
                  cell: (row) => ROLE_LABEL[row.openedByRole] ?? row.openedByRole,
                },
                {
                  header: 'Trạng thái',
                  cell: (row) => (
                    <StatusBadge
                      label={label(DISPUTE_STATUS, row.status)}
                      tone={toneOf(DISPUTE_STATUS, row.status)}
                    />
                  ),
                },
                { header: 'Ngày mở', cell: (row) => formatDateTime(row.at) },
              ]}
            />
          </section>

          <section className="grid gap-3">
            <h2 className="text-lg font-bold">Lịch sử xử lý tài khoản</h2>
            <DataTable
              rows={data.actions}
              rowKey={(row) => row.id}
              empty="Chưa có lần xử lý nào."
              columns={[
                {
                  header: 'Thao tác',
                  cell: (row) => ACCOUNT_ACTION_LABEL[row.action] ?? row.action,
                },
                { header: 'Lý do', cell: (row) => row.reason },
                {
                  header: 'Khiếu nại',
                  cell: (row) =>
                    row.disputeCaseId ? (
                      <Link
                        to={`/admin/disputes/${row.disputeCaseId}`}
                        className="text-primary hover:underline"
                      >
                        #{row.disputeCaseId}
                      </Link>
                    ) : (
                      '—'
                    ),
                },
                { header: 'Quản trị viên', cell: (row) => row.adminName ?? '—' },
                { header: 'Thời điểm', cell: (row) => formatDateTime(row.at) },
              ]}
            />
          </section>
        </>
      )}
    </div>
  );
}

function BookingList({ title, rows }: { title: string; rows: BookingBrief[] }) {
  return (
    <section className="grid gap-3">
      <h2 className="text-lg font-bold">{title}</h2>
      <DataTable
        rows={rows}
        rowKey={(row) => row.id}
        empty="Không có lịch dịch vụ."
        columns={[
          {
            header: 'Lịch',
            cell: (row) => (
              <Link
                to={`/admin/bookings/${row.id}`}
                className="font-semibold text-primary hover:underline"
              >
                #{row.id} · {row.title}
              </Link>
            ),
          },
          { header: 'Bên còn lại', cell: (row) => row.counterpart },
          {
            header: 'Trạng thái',
            cell: (row) => BOOKING_STATUS_LABEL[row.status as BookingStatus] ?? row.status,
          },
          {
            header: 'Thanh toán',
            cell: (row) =>
              PAYMENT_STATUS_LABEL[row.paymentStatus as PaymentStatus] ?? row.paymentStatus,
          },
          {
            header: 'Số tiền',
            align: 'right',
            cell: (row) => (row.amount === null ? '—' : money(row.amount)),
          },
          {
            header: 'Xác nhận',
            cell: (row) => (row.confirmedAt ? formatDateTime(row.confirmedAt) : '—'),
          },
        ]}
      />
    </section>
  );
}
