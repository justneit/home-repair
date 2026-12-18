import { useState, type FormEvent } from 'react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import type { OperationFilter } from '@/features/admin/api';
import { CategorySelect, Field } from '@/features/admin/components/AdminBits';

/** Shared search form of the service request and booking lists. */
export function OperationFilters({
  value,
  onChange,
  statuses,
  bookings,
}: {
  value: OperationFilter;
  onChange: (filter: OperationFilter) => void;
  statuses: Record<string, string>;
  bookings?: { paymentStatuses: Record<string, string> };
}) {
  const [draft, setDraft] = useState(value);
  const set = (patch: Partial<OperationFilter>) =>
    setDraft((current) => ({ ...current, ...patch }));
  function submit(event: FormEvent) {
    event.preventDefault();
    if (draft.from && draft.to && draft.from > draft.to) return;
    onChange({ ...draft, page: 0 });
  }
  return (
    <form
      onSubmit={submit}
      aria-label="Bộ lọc"
      className="flex flex-wrap items-end gap-3 rounded-2xl border bg-card p-4"
    >
      <Field label="Tìm kiếm">
        {(id) => (
          <Input
            id={id}
            value={draft.q ?? ''}
            placeholder="Tiêu đề, khách hàng, thợ hoặc mã"
            onChange={(event) => set({ q: event.target.value })}
          />
        )}
      </Field>
      <Field label="Trạng thái">
        {(id) => (
          <NativeSelect
            id={id}
            value={draft.status ?? ''}
            onChange={(event) => set({ status: event.target.value })}
          >
            <option value="">Tất cả</option>
            {Object.entries(statuses).map(([key, text]) => (
              <option key={key} value={key}>
                {text}
              </option>
            ))}
          </NativeSelect>
        )}
      </Field>
      {bookings && (
        <Field label="Thanh toán">
          {(id) => (
            <NativeSelect
              id={id}
              value={draft.paymentStatus ?? ''}
              onChange={(event) => set({ paymentStatus: event.target.value })}
            >
              <option value="">Tất cả</option>
              {Object.entries(bookings.paymentStatuses).map(([key, text]) => (
                <option key={key} value={key}>
                  {text}
                </option>
              ))}
            </NativeSelect>
          )}
        </Field>
      )}
      <Field label="Danh mục">
        {(id) => (
          <CategorySelect
            id={id}
            value={draft.categoryId ?? ''}
            onChange={(categoryId) => set({ categoryId })}
          />
        )}
      </Field>
      <Field label="Mã tỉnh/thành">
        {(id) => (
          <Input
            id={id}
            className="w-28"
            value={draft.province ?? ''}
            placeholder="VD: 01"
            onChange={(event) => set({ province: event.target.value })}
          />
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
      {bookings && (
        <label className="flex min-h-10 items-center gap-2 text-sm">
          <input
            type="checkbox"
            className="size-4 accent-primary"
            checked={draft.disputedOnly ?? false}
            onChange={(event) => set({ disputedOnly: event.target.checked })}
          />
          Có khiếu nại
        </label>
      )}
      <Button type="submit">Lọc</Button>
      <Button
        type="button"
        variant="ghost"
        onClick={() => {
          setDraft({ page: 0 });
          onChange({ page: 0 });
        }}
      >
        Xóa bộ lọc
      </Button>
    </form>
  );
}
