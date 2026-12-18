import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useState, type FormEvent } from 'react';
import { PageHeader } from '@/components/PageHeader';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { adminApi, adminKeys, type AuditFilter, type AuditRow } from '@/features/admin/api';
import { Field, QueryState, StatusBadge } from '@/features/admin/components/AdminBits';
import { defaultPeriod } from '@/features/admin/period';
import { AUDIT_CATEGORY } from '@/features/admin/labels';
import { DataTable } from '@/features/finance/components/FinanceBits';
import { formatDateTime } from '@/features/service-requests/lib/labels';
import { Pager } from '@/pages/admin/finance/shared';

const INITIAL = (): AuditFilter => ({ page: 0, ...defaultPeriod(90) });

export function AdminAuditLogsPage() {
  const [filter, setFilter] = useState<AuditFilter>(INITIAL);
  const [draft, setDraft] = useState<AuditFilter>(filter);
  const [selected, setSelected] = useState<AuditRow | null>(null);
  const facets = useQuery({ queryKey: adminKeys.auditFacets, queryFn: adminApi.auditFacets });
  const logs = useQuery({
    queryKey: adminKeys.audit(filter),
    queryFn: () => adminApi.audit(filter),
    placeholderData: keepPreviousData,
  });
  const set = (patch: Partial<AuditFilter>) => setDraft((current) => ({ ...current, ...patch }));
  function submit(event: FormEvent) {
    event.preventDefault();
    setFilter({ ...draft, page: 0 });
  }
  return (
    <div className="grid gap-6">
      <PageHeader
        eyebrow="Cài đặt & nhật ký"
        title="Nhật ký quản trị"
        description="Bản ghi bất biến của các thao tác quản trị: không thể sửa hoặc xóa. Thông tin nhạy cảm (số tài khoản, giấy tờ, email) được che bớt."
      />
      <form
        onSubmit={submit}
        aria-label="Bộ lọc nhật ký"
        className="flex flex-wrap items-end gap-3 rounded-2xl border bg-card p-4"
      >
        <Field label="Tìm kiếm">
          {(id) => (
            <Input
              id={id}
              value={draft.q ?? ''}
              onChange={(event) => set({ q: event.target.value })}
              placeholder="Lý do, thao tác, người thực hiện"
            />
          )}
        </Field>
        <Field label="Nhóm">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.category ?? ''}
              onChange={(event) => set({ category: event.target.value })}
            >
              <option value="">Tất cả</option>
              {Object.entries(AUDIT_CATEGORY).map(([key, text]) => (
                <option key={key} value={key}>
                  {text}
                </option>
              ))}
            </NativeSelect>
          )}
        </Field>
        <Field label="Thao tác">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.action ?? ''}
              onChange={(event) => set({ action: event.target.value })}
            >
              <option value="">Tất cả</option>
              {facets.data?.actions.map((action) => (
                <option key={action} value={action}>
                  {action}
                </option>
              ))}
            </NativeSelect>
          )}
        </Field>
        <Field label="Đối tượng">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.resourceType ?? ''}
              onChange={(event) => set({ resourceType: event.target.value })}
            >
              <option value="">Tất cả</option>
              {facets.data?.resourceTypes.map((type) => (
                <option key={type} value={type}>
                  {type}
                </option>
              ))}
            </NativeSelect>
          )}
        </Field>
        <Field label="Mã đối tượng">
          {(id) => (
            <Input
              id={id}
              className="w-28"
              inputMode="numeric"
              value={draft.resourceId ?? ''}
              onChange={(event) => set({ resourceId: event.target.value.replace(/\D/g, '') })}
            />
          )}
        </Field>
        <Field label="Quản trị viên">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.adminId ?? ''}
              onChange={(event) => set({ adminId: event.target.value })}
            >
              <option value="">Tất cả</option>
              {facets.data?.admins.map((admin) => (
                <option key={admin.id} value={admin.id}>
                  {admin.name}
                </option>
              ))}
            </NativeSelect>
          )}
        </Field>
        <Field label="Từ ngày">
          {(id) => (
            <Input
              id={id}
              type="date"
              value={draft.from ?? ''}
              onChange={(event) => set({ from: event.target.value })}
            />
          )}
        </Field>
        <Field label="Đến ngày">
          {(id) => (
            <Input
              id={id}
              type="date"
              value={draft.to ?? ''}
              onChange={(event) => set({ to: event.target.value })}
            />
          )}
        </Field>
        <Button type="submit">Lọc</Button>
      </form>
      <QueryState query={logs} label="nhật ký" />
      {logs.data && (
        <>
          <p className="text-sm text-muted-foreground" aria-live="polite">
            {logs.data.totalElements} bản ghi
          </p>
          <DataTable
            rows={logs.data.items}
            rowKey={(row) => row.id}
            empty="Không có bản ghi phù hợp."
            columns={[
              { header: 'Thời điểm', cell: (row) => formatDateTime(row.createdAt) },
              { header: 'Quản trị viên', cell: (row) => row.adminName ?? '—' },
              {
                header: 'Thao tác',
                cell: (row) => (
                  <button
                    type="button"
                    onClick={() => setSelected(row)}
                    className="grid gap-0.5 rounded text-left font-semibold text-primary outline-none hover:underline focus-visible:ring-[3px] focus-visible:ring-ring/40"
                  >
                    {row.action}
                    <span className="text-xs font-normal text-muted-foreground">
                      {AUDIT_CATEGORY[row.category] ?? row.category}
                    </span>
                  </button>
                ),
              },
              {
                header: 'Đối tượng',
                cell: (row) => `${row.resourceType}${row.resourceId ? ` #${row.resourceId}` : ''}`,
              },
              {
                header: 'Lý do',
                cell: (row) => <span className="line-clamp-2">{row.reason ?? '—'}</span>,
              },
              {
                header: 'Kết quả',
                cell: (row) => (
                  <StatusBadge
                    label={row.outcome}
                    tone={row.outcome === 'SUCCESS' ? 'success' : 'muted'}
                  />
                ),
              },
            ]}
          />
          <Pager
            page={logs.data.page}
            totalPages={logs.data.totalPages}
            onPage={(page) => setFilter((current) => ({ ...current, page }))}
          />
        </>
      )}
      {selected && (
        <section
          aria-labelledby="audit-detail"
          className="grid gap-3 rounded-2xl border bg-card p-5 text-sm"
        >
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 id="audit-detail" className="text-lg font-bold">
              Bản ghi #{selected.id} · {selected.action}
            </h2>
            <Button variant="ghost" size="sm" onClick={() => setSelected(null)}>
              Đóng
            </Button>
          </div>
          <dl className="grid gap-2 sm:grid-cols-2">
            {[
              ['Thời điểm', formatDateTime(selected.createdAt)],
              [
                'Quản trị viên',
                `${selected.adminName ?? '—'}${selected.adminId ? ` (#${selected.adminId})` : ''}`,
              ],
              ['Nhóm', AUDIT_CATEGORY[selected.category] ?? selected.category],
              [
                'Đối tượng',
                `${selected.resourceType}${selected.resourceId ? ` #${selected.resourceId}` : ''}`,
              ],
              ['Kết quả', selected.outcome],
              ['Nguồn', selected.source ?? 'ADMIN'],
              ['Lý do', selected.reason ?? '—'],
              ['Trước', selected.before ?? '—'],
              ['Sau', selected.after ?? '—'],
            ].map(([term, value]) => (
              <div key={term} className="grid gap-0.5">
                <dt className="text-muted-foreground">{term}</dt>
                <dd className="font-medium break-words whitespace-pre-wrap">{value}</dd>
              </div>
            ))}
          </dl>
        </section>
      )}
    </div>
  );
}
