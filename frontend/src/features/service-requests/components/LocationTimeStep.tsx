import { useQueryClient } from '@tanstack/react-query';
import { MapPin, Pencil, Plus } from 'lucide-react';
import { useEffect, useMemo, useRef, useState } from 'react';
import { useFormContext, useWatch } from 'react-hook-form';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { CustomerAddressForm } from '@/features/customer/components/CustomerAddressForm';
import { addressLabels } from '@/features/customer/customer-schemas';
import {
  formatAddress,
  useCustomerAddresses,
} from '@/features/service-requests/api/use-customer-addresses';
import { formatMoney, SCHEDULE_OPTIONS } from '@/features/service-requests/lib/labels';
import {
  addDays,
  CURRENT_ADDRESS,
  MAX_SCHEDULE_DAYS,
  vietnamNow,
  type RequestFormValues,
} from '@/features/service-requests/lib/request-form';
import type { RequestAddress } from '@/features/service-requests/types';

const BUDGET_PRESETS = [300_000, 500_000, 1_000_000, 2_000_000];
const optionCard =
  'flex cursor-pointer items-start gap-3 rounded-xl border bg-card p-3 text-sm transition-colors hover:border-primary/40 has-checked:border-primary has-checked:bg-highlight/20 has-focus-visible:ring-[3px] has-focus-visible:ring-ring/40';

/** Step 2: where (saved address, default preselected) and when, plus the optional budget. */
export function LocationTimeStep({ currentAddress }: { currentAddress?: RequestAddress }) {
  const { user } = useAuth();
  const client = useQueryClient();
  const addresses = useCustomerAddresses();
  const {
    register,
    setValue,
    getValues,
    control,
    formState: { errors },
  } = useFormContext<RequestFormValues>();
  const [budgetOpen] = useState(() => Boolean(getValues('estimatedBudget')));
  const options = useRef<HTMLDetailsElement>(null);
  const [addressId, scheduleType, estimatedBudget] = useWatch({
    control,
    name: ['addressId', 'scheduleType', 'estimatedBudget'],
  });
  const [adding, setAdding] = useState(false);
  const saved = useMemo(() => addresses.data ?? [], [addresses.data]);
  const [editingAddressId, setEditingAddressId] = useState<number>();
  const selectedAddress = saved.find(({ id }) => String(id) === addressId);
  const editingAddress = saved.find(({ id }) => id === editingAddressId);
  const showForm =
    editingAddress || adding || (addresses.isSuccess && saved.length === 0 && !currentAddress);

  // Smart default: the customer's default address (the API lists it first).
  useEffect(() => {
    const known = addressId === CURRENT_ADDRESS || saved.some(({ id }) => String(id) === addressId);
    if (addresses.isSuccess && !known) {
      setValue('addressId', saved[0] ? String(saved[0].id) : '');
    }
  }, [addresses.isSuccess, saved, addressId, setValue]);

  // Reveal the collapsed budget field when it needs attention.
  useEffect(() => {
    if (errors.estimatedBudget && options.current) options.current.open = true;
  }, [errors.estimatedBudget]);

  const today = vietnamNow().date;

  return (
    <div className="grid gap-7">
      <fieldset className="grid min-w-0 gap-3">
        <legend className="mb-3 text-sm font-semibold">Địa chỉ cần sửa chữa</legend>
        {addresses.isPending && <AccountLoading>Đang tải sổ địa chỉ…</AccountLoading>}
        {addresses.isError && (
          <AccountFeedback error={addresses.error} retry={() => void addresses.refetch()} />
        )}
        <div
          className="grid gap-2"
          aria-describedby={errors.addressId ? 'request-address-error' : undefined}
        >
          {currentAddress && (
            <label className={optionCard}>
              <input
                type="radio"
                value={CURRENT_ADDRESS}
                className="mt-1 accent-primary"
                {...register('addressId')}
              />
              <span className="grid min-w-0 gap-0.5">
                <span className="font-semibold">Giữ địa chỉ hiện tại của yêu cầu</span>
                <span className="wrap-anywhere">{formatAddress(currentAddress)}</span>
                <span className="text-muted-foreground">
                  {currentAddress.contactName} · {currentAddress.contactPhone}
                </span>
              </span>
            </label>
          )}
          {saved.map((address) => (
            <label key={address.id} className={optionCard}>
              <input
                type="radio"
                value={String(address.id)}
                className="mt-1 accent-primary"
                {...register('addressId')}
              />
              <span className="grid min-w-0 gap-0.5">
                <span className="flex flex-wrap items-center gap-2 font-semibold">
                  {addressLabels[address.label]}
                  {address.isDefault && <Badge variant="highlight">Mặc định</Badge>}
                </span>
                <span className="wrap-anywhere">{formatAddress(address)}</span>
                <span className="text-muted-foreground">
                  {address.contactName} · {address.contactPhone}
                </span>
              </span>
            </label>
          ))}
        </div>
        {errors.addressId && !showForm && (
          <p id="request-address-error" className="text-sm text-destructive">
            {errors.addressId.message}
          </p>
        )}
        {showForm && user ? (
          <div className="grid gap-2">
            {saved.length === 0 && !currentAddress && (
              <p className="flex items-center gap-2 text-sm text-muted-foreground">
                <MapPin className="size-4 shrink-0" aria-hidden="true" />
                Thêm địa chỉ đầu tiên. Địa chỉ sẽ được lưu vào sổ địa chỉ để dùng lần sau.
              </p>
            )}
            <CustomerAddressForm
              key={editingAddress?.id ?? 'new'}
              address={editingAddress}
              contact={user}
              onSaved={async (_message, address) => {
                await client.invalidateQueries({ queryKey: ['customer', 'addresses', user.id] });
                setValue('addressId', String(address.id), { shouldValidate: true });
                setAdding(false);
                setEditingAddressId(undefined);
              }}
              onCancel={() => {
                setAdding(false);
                setEditingAddressId(undefined);
              }}
            />
          </div>
        ) : (
          addresses.isSuccess && (
            <div className="flex flex-wrap gap-2">
              <Button variant="outline" onClick={() => setAdding(true)}>
                <Plus aria-hidden="true" /> Dùng địa chỉ khác
              </Button>
              {selectedAddress && (
                <Button variant="outline" onClick={() => setEditingAddressId(selectedAddress.id)}>
                  <Pencil aria-hidden="true" /> Chỉnh ghim địa chỉ đã lưu
                </Button>
              )}
            </div>
          )
        )}
      </fieldset>

      <fieldset className="grid min-w-0 gap-3">
        <legend className="mb-3 text-sm font-semibold">Bạn muốn thợ đến khi nào?</legend>
        <div className="grid grid-cols-2 gap-2">
          {SCHEDULE_OPTIONS.map(({ value, label, hint }) => (
            <label key={value} className={optionCard}>
              <input type="radio" value={value} className="sr-only" {...register('scheduleType')} />
              <span className="grid gap-0.5">
                <span className="font-semibold">{label}</span>
                <span className="text-xs text-muted-foreground">{hint}</span>
              </span>
            </label>
          ))}
        </div>
        {scheduleType === 'SPECIFIC' && (
          <div className="grid gap-3 rounded-xl border bg-background p-3 sm:grid-cols-2">
            <div className="grid gap-2">
              <Label htmlFor="request-date">Ngày</Label>
              <Input
                {...fieldA11y('request-date', errors.preferredDate?.message)}
                type="date"
                min={today}
                max={addDays(today, MAX_SCHEDULE_DAYS)}
                {...register('preferredDate')}
              />
            </div>
            <div className="grid gap-2">
              <Label htmlFor="request-time">Giờ</Label>
              <Input
                id="request-time"
                type="time"
                step={900}
                aria-invalid={errors.preferredDate ? true : undefined}
                {...register('preferredTime')}
              />
            </div>
            {errors.preferredDate && (
              <p id="request-date-error" className="text-sm text-destructive sm:col-span-2">
                {errors.preferredDate.message}
              </p>
            )}
          </div>
        )}
      </fieldset>

      <details ref={options} className="rounded-xl border bg-card" open={budgetOpen}>
        <summary className="flex min-h-12 cursor-pointer list-none items-center justify-between gap-3 rounded-xl px-4 text-sm font-semibold outline-none focus-visible:ring-[3px] focus-visible:ring-ring/40 [&::-webkit-details-marker]:hidden">
          Tùy chọn thêm
          <span className="font-normal text-muted-foreground">Không bắt buộc</span>
        </summary>
        <div className="grid gap-2 border-t p-4">
          <Label htmlFor="request-budget">Ngân sách dự kiến (₫)</Label>
          <p id="request-budget-hint" className="text-xs text-muted-foreground">
            Chỉ để thợ tham khảo, không phải giá dịch vụ đã chốt. Giá thực tế do bạn và thợ thống
            nhất.
          </p>
          <Input
            {...fieldA11y('request-budget', errors.estimatedBudget?.message)}
            aria-describedby={
              errors.estimatedBudget
                ? 'request-budget-hint request-budget-error'
                : 'request-budget-hint'
            }
            inputMode="numeric"
            autoComplete="off"
            placeholder="Ví dụ: 500000"
            {...register('estimatedBudget', {
              setValueAs: (value: string) => value.replace(/\D/gu, ''),
            })}
          />
          <div className="flex flex-wrap gap-2">
            {BUDGET_PRESETS.map((amount) => (
              <Button
                key={amount}
                variant="outline"
                size="sm"
                aria-pressed={estimatedBudget === String(amount)}
                className="aria-pressed:border-primary aria-pressed:bg-highlight/20"
                onClick={() =>
                  setValue('estimatedBudget', String(amount), {
                    shouldDirty: true,
                    shouldValidate: true,
                  })
                }
              >
                {formatMoney(amount)}
              </Button>
            ))}
            {estimatedBudget && (
              <Button
                variant="ghost"
                size="sm"
                onClick={() => setValue('estimatedBudget', '', { shouldValidate: true })}
              >
                Bỏ ngân sách
              </Button>
            )}
          </div>
          {errors.estimatedBudget && (
            <p id="request-budget-error" className="text-sm text-destructive">
              {errors.estimatedBudget.message}
            </p>
          )}
        </div>
      </details>
    </div>
  );
}
