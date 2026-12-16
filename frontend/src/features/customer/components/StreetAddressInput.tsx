import { useQuery } from '@tanstack/react-query';
import { Route } from 'lucide-react';
import type { ComponentProps } from 'react';
import { customerApi } from '@/features/customer/api/customer-api';
import { streetSuggestions } from '@/features/customer/address-search';
import { AddressCombobox } from '@/features/customer/components/AddressCombobox';

export function StreetAddressInput({
  province,
  ward,
  value,
  onChange,
  ...props
}: {
  province: string;
  ward: string;
  value: string;
  onChange: (value: string) => void;
} & Omit<ComponentProps<'input'>, 'value' | 'onChange'>) {
  const enabled = Boolean(province && ward);
  const streets = useQuery({
    queryKey: ['customer', 'locations', 'streets', province, ward],
    queryFn: ({ signal }) => customerApi.streets(province, ward, signal),
    enabled,
    staleTime: Infinity,
    retry: false,
  });
  const matches = streetSuggestions(value, streets.data ?? []);
  let status: string | undefined;
  if (value.trim().length >= 2 && enabled) {
    if (streets.isPending) status = 'Đang tải tên đường…';
    else if (streets.isError) status = 'Chưa tải được gợi ý. Bạn vẫn có thể nhập địa chỉ.';
    else if (!matches.length) status = 'Bạn có thể tiếp tục nhập địa chỉ.';
  }
  return (
    <div className="grid gap-2">
      <AddressCombobox
        {...props}
        id="address-street"
        icon={Route}
        value={value}
        autoComplete="off"
        maxLength={255}
        placeholder="Số nhà, tên đường hoặc thôn, ấp"
        options={matches}
        status={status}
        onChange={(event) => onChange(event.target.value)}
        onSelect={(option) => onChange(option.value)}
      />
      {enabled && (
        <p className="text-xs text-muted-foreground">
          Dữ liệu tên đường ©{' '}
          <a
            href="https://www.openstreetmap.org/copyright"
            target="_blank"
            rel="noreferrer"
            className="underline underline-offset-2 hover:text-primary"
          >
            OpenStreetMap
          </a>
        </p>
      )}
    </div>
  );
}
