import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Building2, Home, MapPin, Plus } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { IconTile } from '@/components/IconTile';
import { PageHeader } from '@/components/PageHeader';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent } from '@/components/ui/card';
import { useAuth } from '@/features/auth/hooks/useAuth';
import { customerApi, type Address } from '@/features/customer/api/customer-api';
import { AccountFeedback, AccountLoading } from '@/features/customer/components/AccountFeedback';
import { ConfirmDialog } from '@/features/customer/components/ConfirmDialog';
import { CustomerAddressForm } from '@/features/customer/components/CustomerAddressForm';
import { CUSTOMER_PAGES } from '@/features/customer/customer-routes';
import { addressLabels } from '@/features/customer/customer-schemas';

const icons = { HOME: Home, WORK: Building2, OTHER: MapPin };

export function CustomerAddressesPage() {
  const { user } = useAuth();
  const client = useQueryClient();
  const key = ['customer', 'addresses', user?.id] as const;
  const addresses = useQuery({ queryKey: key, queryFn: customerApi.listAddresses });
  const [form, setForm] = useState<{ address?: Address } | null>(null);
  const [target, setTarget] = useState<Address | null>(null);
  const [message, setMessage] = useState('');
  const addButton = useRef<HTMLButtonElement>(null);
  const formRegion = useRef<HTMLDivElement>(null);
  const listRegion = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (form) formRegion.current?.focus();
  }, [form]);

  async function refreshAddresses(notice: string) {
    await client.invalidateQueries({ queryKey: key });
    setMessage(notice);
  }

  const remove = useMutation({
    mutationFn: customerApi.deleteAddress,
    async onSuccess() {
      await refreshAddresses('Đã xóa địa chỉ.');
      setTarget(null);
      listRegion.current?.focus();
    },
  });
  const setDefault = useMutation({
    mutationFn: customerApi.setDefault,
    onSuccess: () => refreshAddresses('Đã đổi địa chỉ mặc định.'),
  });
  const busy = remove.isPending || setDefault.isPending;

  function closeForm() {
    setForm(null);
    addButton.current?.focus();
  }

  return (
    <section className="grid min-w-0 gap-6">
      <PageHeader
        title={CUSTOMER_PAGES.addresses.label}
        description="Lưu địa chỉ bạn thường dùng khi cần đặt dịch vụ tại nhà."
        actions={
          addresses.data &&
          addresses.data.length > 0 && (
            <Button
              ref={addButton}
              variant={form ? 'outline' : 'highlight'}
              disabled={Boolean(form) || busy}
              onClick={() => {
                setMessage('');
                setForm({});
              }}
            >
              <Plus aria-hidden="true" /> Thêm địa chỉ
            </Button>
          )
        }
      />
      <AccountFeedback message={message} />
      <AccountFeedback error={setDefault.error} />
      {addresses.isPending && <AccountLoading>Đang tải địa chỉ…</AccountLoading>}
      {addresses.isError && (
        <AccountFeedback error={addresses.error} retry={() => void addresses.refetch()} />
      )}
      {form && user && (
        <div ref={formRegion} tabIndex={-1}>
          <CustomerAddressForm
            key={form.address?.id ?? 'new'}
            address={form.address}
            contact={user}
            onSaved={async (notice) => {
              await refreshAddresses(notice);
              closeForm();
            }}
            onCancel={closeForm}
          />
        </div>
      )}
      <div ref={listRegion} tabIndex={-1} className="grid gap-4">
        {!form && addresses.data?.length === 0 && (
          <Card>
            <CardContent className="grid justify-items-center gap-3 py-6 text-center">
              <IconTile icon={MapPin} />
              <h2 className="text-xl font-bold">Bạn chưa lưu địa chỉ nào</h2>
              <p className="text-sm text-muted-foreground">
                Địa chỉ đầu tiên sẽ được đặt làm mặc định.
              </p>
              <Button
                variant="highlight"
                onClick={() => {
                  setMessage('');
                  setForm({});
                }}
              >
                <Plus aria-hidden="true" /> Thêm địa chỉ đầu tiên
              </Button>
            </CardContent>
          </Card>
        )}
        {addresses.data?.map((address) => (
          <Card key={address.id}>
            <CardContent className="grid gap-4">
              <div className="flex min-w-0 items-start gap-3">
                <IconTile icon={icons[address.label]} />
                <div className="grid min-w-0 gap-1">
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="font-bold">{addressLabels[address.label]}</h2>
                    {address.isDefault && <Badge variant="highlight">Mặc định</Badge>}
                  </div>
                  <p className="text-sm font-medium wrap-anywhere">
                    {address.contactName}{' '}
                    <span className="text-muted-foreground">· {address.contactPhone}</span>
                  </p>
                  <p className="text-sm wrap-anywhere">
                    {address.streetAddress}, {address.wardName}, {address.provinceName}
                  </p>
                  {address.notes && (
                    <p className="text-sm wrap-anywhere whitespace-pre-wrap text-muted-foreground">
                      {address.notes}
                    </p>
                  )}
                </div>
              </div>
              <div className="flex flex-wrap gap-2 border-t pt-4">
                {!address.isDefault && (
                  <Button
                    variant="outline"
                    disabled={busy || Boolean(form)}
                    onClick={() => {
                      setMessage('');
                      setDefault.mutate(address.id);
                    }}
                  >
                    {setDefault.isPending && setDefault.variables === address.id
                      ? 'Đang lưu…'
                      : 'Đặt làm mặc định'}
                  </Button>
                )}
                <Button
                  variant="ghost"
                  disabled={busy || Boolean(form)}
                  onClick={() => {
                    setMessage('');
                    setForm({ address });
                  }}
                >
                  Chỉnh sửa
                </Button>
                <Button
                  variant="ghost"
                  className="text-destructive"
                  disabled={busy || Boolean(form)}
                  onClick={() => {
                    setMessage('');
                    remove.reset();
                    setTarget(address);
                  }}
                >
                  Xóa
                </Button>
              </div>
            </CardContent>
          </Card>
        ))}
      </div>
      {target && (
        <ConfirmDialog
          title="Xóa địa chỉ này?"
          detail={
            target.isDefault && (addresses.data?.length ?? 0) > 1
              ? 'Địa chỉ còn lại được lưu sớm nhất sẽ trở thành địa chỉ mặc định.'
              : target.streetAddress
          }
          action="Xóa địa chỉ"
          pending={remove.isPending}
          error={remove.error}
          onCancel={() => setTarget(null)}
          onConfirm={() => remove.mutate(target.id)}
        />
      )}
    </section>
  );
}
