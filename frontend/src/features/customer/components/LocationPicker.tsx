import type { LucideIcon } from 'lucide-react';
import { useState } from 'react';
import { fieldA11y } from '@/features/auth/lib/field-a11y';
import type { LocationOption } from '@/features/customer/api/customer-api';
import { normalizeAddressSearch } from '@/features/customer/address-search';
import { AddressCombobox } from '@/features/customer/components/AddressCombobox';

export function LocationPicker({
  id,
  label,
  icon,
  locations,
  selected,
  fallbackName,
  placeholder,
  error,
  disabled,
  onSelect,
  onBlur,
  inputRef,
}: {
  id: string;
  label: string;
  icon: LucideIcon;
  locations: LocationOption[];
  selected: string;
  fallbackName?: string;
  placeholder: string;
  error?: string;
  disabled: boolean;
  onSelect: (code: string) => void;
  onBlur: () => void;
  inputRef: (input: HTMLInputElement | null) => void;
}) {
  const [search, setSearch] = useState<string | null>(null);
  const selectedName = locations.find(({ code }) => code === selected)?.name ?? fallbackName ?? '';
  const term = normalizeAddressSearch(search ?? '');
  const options = locations
    .filter(({ name }) => normalizeAddressSearch(name).includes(term))
    .map(({ code, name }) => ({ id: code, label: name }));

  return (
    <AddressCombobox
      {...fieldA11y(id, error)}
      id={id}
      aria-label={label}
      icon={icon}
      ref={inputRef}
      value={search ?? selectedName}
      autoComplete="off"
      placeholder={placeholder}
      disabled={disabled}
      options={options}
      selectedId={selected}
      status="Không tìm thấy khu vực phù hợp."
      disclosure
      onOpen={() => setSearch('')}
      onDismiss={() => setSearch(null)}
      onChange={(event) => setSearch(event.target.value)}
      onBlur={onBlur}
      onSelect={(option) => onSelect(option.id)}
    />
  );
}
