import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { PageHeader } from '@/components/PageHeader';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { adminApi, adminKeys, type UserFilter } from '@/features/admin/api';
import { Field, QueryState, StatusBadge } from '@/features/admin/components/AdminBits';
import {
  ACCOUNT_STATUS,
  AVAILABILITY_LABEL,
  label,
  ROLE_LABEL,
  toneOf,
  VERIFICATION_STATUS,
} from '@/features/admin/labels';
import { DataTable } from '@/features/finance/components/FinanceBits';
import { money } from '@/features/finance/labels';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { Pager } from '@/pages/admin/finance/shared';

const INITIAL: UserFilter = { page: 0, sort: 'NEWEST' };

export function AdminUsersPage() {
  const [filter, setFilter] = useState<UserFilter>(INITIAL);
  const [draft, setDraft] = useState<UserFilter>(INITIAL);
  const users = useQuery({
    queryKey: adminKeys.users(filter),
    queryFn: () => adminApi.users(filter),
    placeholderData: keepPreviousData,
  });

  function submit(event: FormEvent) {
    event.preventDefault();
    setFilter({ ...draft, page: 0 });
  }
  const set = (patch: Partial<UserFilter>) => setDraft((current) => ({ ...current, ...patch }));

  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Quản lý người dùng"
        title="Người dùng"
        description="Tìm kiếm khách hàng và thợ, xem hoạt động, công nợ, khiếu nại và tình trạng tài khoản."
      />
      <form
        onSubmit={submit}
        aria-label="Bộ lọc người dùng"
        className="flex flex-wrap items-end gap-3 rounded-2xl border bg-card p-4"
      >
        <Field label="Tìm kiếm">
          {(id) => (
            <Input
              id={id}
              value={draft.q ?? ''}
              placeholder="Tên, email, SĐT hoặc mã"
              onChange={(event) => set({ q: event.target.value })}
            />
          )}
        </Field>
        <Field label="Vai trò">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.role ?? ''}
              onChange={(event) => set({ role: event.target.value })}
            >
              <option value="">Tất cả</option>
              <option value="CUSTOMER">Khách hàng</option>
              <option value="WORKER">Thợ</option>
            </NativeSelect>
          )}
        </Field>
        <Field label="Tài khoản">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.status ?? ''}
              onChange={(event) => set({ status: event.target.value })}
            >
              <option value="">Tất cả</option>
              {Object.entries(ACCOUNT_STATUS).map(([key, value]) => (
                <option key={key} value={key}>
                  {value.label}
                </option>
              ))}
            </NativeSelect>
          )}
        </Field>
        <Field label="Xác minh thợ">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.verification ?? ''}
              onChange={(event) => set({ verification: event.target.value })}
            >
              <option value="">Tất cả</option>
              {Object.entries(VERIFICATION_STATUS).map(([key, value]) => (
                <option key={key} value={key}>
                  {value.label}
                </option>
              ))}
            </NativeSelect>
          )}
        </Field>
        <Field label="Sắp xếp">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.sort ?? 'NEWEST'}
              onChange={(event) => set({ sort: event.target.value })}
            >
              <option value="NEWEST">Mới đăng ký</option>
              <option value="OLDEST">Cũ nhất</option>
              <option value="NAME">Tên</option>
              <option value="RATING">Điểm đánh giá</option>
              <option value="DEBT">Công nợ</option>
            </NativeSelect>
          )}
        </Field>
        <label className="flex min-h-10 items-center gap-2 text-sm">
          <input
            type="checkbox"
            className="size-4 accent-primary"
            checked={draft.debtOnly ?? false}
            onChange={(event) => set({ debtOnly: event.target.checked })}
          />
          Chỉ thợ có công nợ
        </label>
        <Button type="submit">Lọc</Button>
        <Button
          type="button"
          variant="ghost"
          onClick={() => {
            setDraft(INITIAL);
            setFilter(INITIAL);
          }}
        >
          Xóa bộ lọc
        </Button>
      </form>
      <QueryState query={users} label="danh sách người dùng" />
      {users.data && (
        <>
          <p className="text-sm text-muted-foreground" aria-live="polite">
            {users.data.totalElements} người dùng
          </p>
          <DataTable
            rows={users.data.items}
            rowKey={(row) => row.id}
            empty="Không có người dùng phù hợp."
            columns={[
              {
                header: 'Người dùng',
                cell: (row) => (
                  <Link
                    to={`/admin/users/${row.id}`}
                    className="grid gap-0.5 rounded font-semibold text-primary outline-none hover:underline focus-visible:ring-[3px] focus-visible:ring-ring/40"
                  >
                    {row.fullName}
                    <span className="text-xs font-normal text-muted-foreground">
                      #{row.id} · {row.email ?? row.phoneNumber ?? '—'}
                    </span>
                  </Link>
                ),
              },
              { header: 'Vai trò', cell: (row) => ROLE_LABEL[row.role] ?? row.role },
              {
                header: 'Tài khoản',
                cell: (row) => (
                  <StatusBadge
                    label={label(ACCOUNT_STATUS, row.status)}
                    tone={toneOf(ACCOUNT_STATUS, row.status)}
                  />
                ),
              },
              {
                header: 'Xác minh / sẵn sàng',
                cell: (row) =>
                  row.role === 'WORKER' ? (
                    <span className="grid gap-1">
                      <StatusBadge
                        label={label(VERIFICATION_STATUS, row.verificationStatus)}
                        tone={toneOf(VERIFICATION_STATUS, row.verificationStatus)}
                      />
                      <span className="text-xs text-muted-foreground">
                        {row.availability ? AVAILABILITY_LABEL[row.availability] : '—'}
                      </span>
                    </span>
                  ) : (
                    '—'
                  ),
              },
              {
                header: 'Hoạt động',
                cell: (row) => (
                  <span className="text-xs text-muted-foreground">
                    {row.activeBookings} lịch đang mở · {row.openCases} khiếu nại · {row.warnings}{' '}
                    cảnh báo
                  </span>
                ),
              },
              {
                header: 'Đánh giá',
                align: 'right',
                cell: (row) =>
                  row.averageRating === null ? '—' : `${row.averageRating}★ (${row.reviewCount})`,
              },
              {
                header: 'Công nợ',
                align: 'right',
                cell: (row) => (row.role === 'WORKER' ? money(row.debt) : '—'),
              },
              { header: 'Đăng ký', cell: (row) => formatDateTime(row.createdAt) },
            ]}
          />
          <Pager
            page={users.data.page}
            totalPages={users.data.totalPages}
            onPage={(page) => setFilter((current) => ({ ...current, page }))}
          />
        </>
      )}
    </div>
  );
}
