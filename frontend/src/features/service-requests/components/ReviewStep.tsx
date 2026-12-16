import { Info, Pencil } from 'lucide-react';
import type { ReactNode } from 'react';
import { useFormContext } from 'react-hook-form';
import { Alert } from '@/components/ui/alert';
import { Button } from '@/components/ui/button';
import {
  formatAddress,
  useCustomerAddresses,
} from '@/features/service-requests/api/use-customer-addresses';
import { formatMoney, scheduleLabel } from '@/features/service-requests/lib/labels';
import {
  CURRENT_ADDRESS,
  vietnamNow,
  type RequestFormValues,
} from '@/features/service-requests/lib/request-form';
import type { RequestAddress } from '@/features/service-requests/types';

/** Step 3: a concise summary; each section links back to the step that edits it. */
export function ReviewStep({
  categoryName,
  attachmentNames,
  currentAddress,
  onEdit,
}: {
  categoryName?: string;
  attachmentNames: string[];
  currentAddress?: RequestAddress;
  onEdit: (step: number) => void;
}) {
  const values = useFormContext<RequestFormValues>().getValues();
  const addresses = useCustomerAddresses();
  const address =
    values.addressId === CURRENT_ADDRESS
      ? currentAddress
      : addresses.data?.find(({ id }) => String(id) === values.addressId);

  return (
    <div className="grid gap-4">
      <Section title="Nhu cầu sửa chữa" onEdit={() => onEdit(0)}>
        <Item label="Dịch vụ">{categoryName ?? '—'}</Item>
        <Item label="Tiêu đề">{values.title.trim()}</Item>
        <Item label="Mô tả">
          <span className="whitespace-pre-line">{values.description.trim()}</span>
        </Item>
        <Item label="Ảnh, video">
          {attachmentNames.length ? attachmentNames.join(', ') : 'Không đính kèm'}
        </Item>
      </Section>
      <Section title="Địa điểm và thời gian" onEdit={() => onEdit(1)}>
        <Item label="Địa chỉ">
          {address ? (
            <>
              {formatAddress(address)}
              <span className="block text-muted-foreground">
                {address.contactName} · {address.contactPhone}
              </span>
            </>
          ) : (
            '—'
          )}
        </Item>
        <Item label="Thời gian">
          {scheduleLabel({
            type: values.scheduleType,
            preferredDate:
              values.scheduleType === 'TODAY' ? vietnamNow().date : values.preferredDate,
            preferredTime: values.preferredTime,
          })}
        </Item>
        <Item label="Ngân sách">
          {values.estimatedBudget
            ? `${formatMoney(Number(values.estimatedBudget))} (tham khảo)`
            : 'Chưa đặt'}
        </Item>
      </Section>
      <Alert variant="info">
        <Info aria-hidden="true" />
        <p>
          Đăng yêu cầu hoàn toàn miễn phí, không cần thanh toán trước. Thông tin liên hệ và địa chỉ
          chính xác chỉ hiển thị cho bạn.
        </p>
      </Alert>
    </div>
  );
}

function Section({
  title,
  onEdit,
  children,
}: {
  title: string;
  onEdit: () => void;
  children: ReactNode;
}) {
  return (
    <section className="grid gap-3 rounded-xl border bg-card p-4">
      <div className="flex items-center justify-between gap-2">
        <h3 className="font-bold">{title}</h3>
        <Button
          variant="ghost"
          size="sm"
          onClick={onEdit}
          aria-label={`Sửa ${title.toLowerCase()}`}
        >
          <Pencil aria-hidden="true" /> Sửa
        </Button>
      </div>
      <dl className="grid gap-3 text-sm">{children}</dl>
    </section>
  );
}

function Item({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="grid gap-0.5 sm:grid-cols-[7rem_minmax(0,1fr)] sm:gap-3">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className="wrap-anywhere">{children}</dd>
    </div>
  );
}
